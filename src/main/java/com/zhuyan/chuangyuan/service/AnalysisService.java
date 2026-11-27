package com.zhuyan.chuangyuan.service;

import com.zhuyan.chuangyuan.fetch.GitHubClient;
import com.zhuyan.chuangyuan.fetch.RepoUrlParser;
import com.zhuyan.chuangyuan.model.AnalysisReport;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.TaskRecord;
import com.zhuyan.chuangyuan.rules.AnalysisRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * 体检编排：异步任务 + 报告缓存。
 * 流程：元数据 → 缓存命中判断 → tarball 下载解压 → 规则分析 → 评分 → AI 建议 → 清理临时目录。
 * 缓存以 owner/repo@commitSha 为键，同 commit 重复查询直接复用，避免全量重算。
 */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final GitHubClient github;
    private final List<AnalysisRule> rules;
    private final ScoringService scoring;
    private final AiAdviceService aiAdvice;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Map<String, TaskRecord> tasks = new ConcurrentHashMap<>();
    private final Map<String, AnalysisReport> reportCache = new ConcurrentHashMap<>();

    public AnalysisService(GitHubClient github, List<AnalysisRule> rules,
                           ScoringService scoring, AiAdviceService aiAdvice) {
        this.github = github;
        this.rules = rules;
        this.scoring = scoring;
        this.aiAdvice = aiAdvice;
    }

    /** 提交分析任务，立即返回 taskId。URL 格式错误在此同步抛出。 */
    public String submit(String repoUrl) {
        RepoUrlParser.Ref ref = RepoUrlParser.parse(repoUrl);
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        TaskRecord task = new TaskRecord(id, "https://github.com/" + ref.fullName(), now());
        tasks.put(id, task);
        pool.submit(() -> run(task, ref));
        return id;
    }

    public TaskRecord get(String taskId) {
        return tasks.get(taskId);
    }

    private void run(TaskRecord task, RepoUrlParser.Ref ref) {
        Path workDir = null;
        try {
            task.running("获取仓库元数据");
            String branch = null;
            String sha = null;
            String commitDate = null;
            String htmlUrl = "https://github.com/" + ref.fullName();
            String description = null;
            boolean metaOk = false;
            try {
                GitHubClient.Meta meta = github.fetchMeta(ref.owner(), ref.repo());
                branch = meta.defaultBranch();
                htmlUrl = meta.htmlUrl();
                description = meta.description();
                GitHubClient.Commit commit = github.fetchLatestCommit(ref.owner(), ref.repo(), branch);
                sha = commit.sha();
                commitDate = commit.date();
                metaOk = true;
            } catch (GitHubClient.RateLimitException e) {
                log.warn("GitHub API 限流，降级为分支猜测模式：{}", e.getMessage());
            }

            String cacheKey = ref.fullName() + "@" + sha;
            if (metaOk && reportCache.containsKey(cacheKey)) {
                task.running("命中缓存");
                task.done(reportCache.get(cacheKey));
                return;
            }

            task.running("下载仓库归档");
            workDir = Files.createTempDirectory("repocheck-");
            GitHubClient.Extracted ex;
            if (branch != null) {
                ex = github.downloadAndExtract(ref.owner(), ref.repo(), branch, workDir);
            } else {
                ex = null;
                for (String candidate : GitHubClient.CANDIDATE_BRANCHES) {
                    try {
                        ex = github.downloadAndExtract(ref.owner(), ref.repo(), candidate, workDir);
                        branch = candidate;
                        break;
                    } catch (Exception ignored) {
                        // 尝试下一个候选分支
                    }
                }
                if (ex == null) {
                    throw new IOException("无法下载仓库归档（API 限流且 main/master 分支均下载失败）");
                }
                sha = "unknown（API 限流，分支为推测）";
            }

            task.running("运行规则分析");
            RepoSnapshot snap = new RepoSnapshot();
            snap.setOwner(ref.owner());
            snap.setRepo(ref.repo());
            snap.setBranch(branch);
            snap.setCommitSha(sha);
            snap.setCommitDate(commitDate);
            snap.setHtmlUrl(htmlUrl);
            snap.setDescription(description);
            snap.setRoot(workDir);
            snap.setFiles(ex.files());
            snap.setTotalBytes(ex.totalBytes());
            snap.setSkippedLargeFiles(ex.skippedLarge());

            List<Finding> findings = new ArrayList<>();
            for (AnalysisRule rule : rules) {
                findings.addAll(rule.check(snap));
            }
            findings.sort(Comparator.comparingInt((Finding f) -> f.severity().getLevel()).reversed());

            ScoringService.Result result = scoring.score(findings);
            AnalysisReport report = new AnalysisReport();
            report.setRepoUrl(htmlUrl);
            report.setOwner(ref.owner());
            report.setRepo(ref.repo());
            report.setBranch(branch);
            report.setCommitSha(sha);
            report.setCommitDate(commitDate);
            report.setAnalyzedAt(now());
            report.setFileCount(ex.files().size());
            report.setTotalBytes(ex.totalBytes());
            report.setScore(result.total());
            report.setGrade(result.grade());
            report.setGradeLabel(result.gradeLabel());
            report.setCategories(result.categories());
            report.setFindings(findings);

            task.running("生成 AI 接入建议");
            report.setAi(aiAdvice.advise(report));

            if (metaOk) {
                reportCache.put(cacheKey, report);
            }
            task.done(report);
        } catch (GitHubClient.RepoNotFoundException e) {
            task.failed(e.getMessage());
        } catch (Exception e) {
            log.error("分析任务失败：{}", task.getId(), e);
            task.failed(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } finally {
            if (workDir != null) {
                deleteTree(workDir);
            }
        }
    }

    private void deleteTree(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响主流程
                }
            });
        } catch (IOException ignored) {
            // 同上
        }
    }

    private String now() {
        return OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
