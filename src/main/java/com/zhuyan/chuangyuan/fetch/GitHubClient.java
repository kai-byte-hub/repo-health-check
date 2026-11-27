package com.zhuyan.chuangyuan.fetch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhuyan.chuangyuan.model.RepoFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * GitHub 数据获取：
 * 1) REST API 取默认分支与最新 commit（仅 2 次配额）；
 * 2) codeload.github.com 一次性下载 tar.gz 全量文件（不占 REST 配额），解压到临时目录。
 * 限流时降级为按 main/master 猜测分支直接下载归档。
 */
@Component
public class GitHubClient {

    public static class RepoNotFoundException extends RuntimeException {
        public RepoNotFoundException(String msg) { super(msg); }
    }

    public static class RateLimitException extends RuntimeException {
        public RateLimitException(String msg) { super(msg); }
    }

    public record Meta(String defaultBranch, String pushedAt, String description, String htmlUrl) {
    }

    public record Commit(String sha, String date) {
    }

    public record Extracted(Path root, List<RepoFile> files, long totalBytes, int skippedLarge) {
    }

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper json = new ObjectMapper();

    @Value("${github.token:}")
    private String githubToken;
    @Value("${fetch.max-entries:30000}")
    private int maxEntries;
    @Value("${fetch.max-total-bytes:424673280}")
    private long maxTotalBytes;
    @Value("${fetch.max-file-bytes:8388608}")
    private long maxFileBytes;

    public Meta fetchMeta(String owner, String repo) {
        JsonNode node = getJson("https://api.github.com/repos/" + owner + "/" + repo);
        return new Meta(
                node.path("default_branch").asText("main"),
                node.path("pushed_at").asText(null),
                node.path("description").asText(null),
                node.path("html_url").asText("https://github.com/" + owner + "/" + repo));
    }

    public Commit fetchLatestCommit(String owner, String repo, String branch) {
        JsonNode node = getJson("https://api.github.com/repos/" + owner + "/" + repo
                + "/commits?sha=" + branch + "&per_page=1");
        if (!node.isArray() || node.isEmpty()) {
            throw new RepoNotFoundException("分支 " + branch + " 不存在或仓库为空");
        }
        JsonNode first = node.get(0);
        return new Commit(first.path("sha").asText(),
                first.path("commit").path("committer").path("date").asText(null));
    }

    /**
     * 下载并解压 tar.gz 归档到 destDir（须为空目录），返回文件清单。
     */
    public Extracted downloadAndExtract(String owner, String repo, String branch, Path destDir) {
        String url = "https://codeload.github.com/" + owner + "/" + repo + "/tar.gz/refs/heads/" + branch;
        HttpRequest req = base(RequestBuilder.get(url)).build();
        Path archive;
        try {
            HttpResponse<InputStream> resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() == 404) {
                throw new RepoNotFoundException("归档不存在：分支 " + branch + "（仓库可能为空或分支名不对）");
            }
            if (resp.statusCode() != 200) {
                throw new IOException("下载归档失败，HTTP " + resp.statusCode());
            }
            archive = destDir.resolve("__archive.tar.gz");
            try (InputStream in = resp.body()) {
                long written = copyLimited(in, archive, maxTotalBytes);
                if (written >= maxTotalBytes) {
                    throw new IOException("仓库归档超过大小上限（" + (maxTotalBytes / 1024 / 1024) + "MB），暂不支持");
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("下载仓库归档失败：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("下载被中断", e);
        }
        try {
            return extract(archive, destDir);
        } catch (IOException e) {
            throw new RuntimeException("解压仓库归档失败：" + e.getMessage(), e);
        }
    }

    private Extracted extract(Path archive, Path destDir) throws IOException {
        List<RepoFile> files = new ArrayList<>();
        long total = 0;
        int entries = 0;
        int skipped = 0;
        try (InputStream fin = Files.newInputStream(archive);
             GZIPInputStream gin = new GZIPInputStream(new BufferedInputStream(fin));
             TarArchiveInputStream tar = new TarArchiveInputStream(gin)) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                if (++entries > maxEntries) {
                    throw new IOException("仓库文件数超过上限（" + maxEntries + "），暂不支持");
                }
                String name = entry.getName();
                int slash = name.indexOf('/');
                // codeload 归档带一层 repo-sha/ 前缀，剥掉
                String rel = slash < 0 ? "" : name.substring(slash + 1);
                if (rel.isEmpty() || rel.contains("..")) {
                    continue;
                }
                Path target = destDir.resolve(rel).normalize();
                if (!target.startsWith(destDir)) {
                    continue; // zip-slip 防护
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                if (entry.isSymbolicLink() || entry.isLink()) {
                    continue;
                }
                Files.createDirectories(target.getParent());
                if (entry.getSize() > maxFileBytes) {
                    skipped++;
                    files.add(new RepoFile(rel.replace('\\', '/'), entry.getSize()));
                    continue; // 超大文件只登记不清盘
                }
                try (OutputStream out = Files.newOutputStream(target)) {
                    total += tar.transferTo(out);
                }
                files.add(new RepoFile(rel.replace('\\', '/'), entry.getSize()));
            }
        } finally {
            Files.deleteIfExists(archive);
        }
        return new Extracted(destDir, files, total, skipped);
    }

    private long copyLimited(InputStream in, Path target, long limit) throws IOException {
        long written = 0;
        byte[] buf = new byte[8192];
        try (OutputStream out = Files.newOutputStream(target)) {
            int n;
            while ((n = in.read(buf)) > 0) {
                written += n;
                if (written > limit) {
                    out.write(buf, 0, n);
                    return written;
                }
                out.write(buf, 0, n);
            }
        }
        return written;
    }

    private JsonNode getJson(String url) {
        HttpRequest req = base(RequestBuilder.get(url))
                .header("Accept", "application/vnd.github+json")
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 404) {
                throw new RepoNotFoundException("仓库不存在或不是公开仓库：" + url);
            }
            if (resp.statusCode() == 403 || resp.statusCode() == 429) {
                throw new RateLimitException("GitHub API 限流（HTTP " + resp.statusCode()
                        + "），可配置 GITHUB_TOKEN 提升额度后重试");
            }
            if (resp.statusCode() != 200) {
                throw new IOException("GitHub API 请求失败，HTTP " + resp.statusCode());
            }
            return json.readTree(resp.body());
        } catch (IOException e) {
            throw new RuntimeException("GitHub API 网络请求失败：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("请求被中断", e);
        }
    }

    private HttpRequest.Builder base(HttpRequest.Builder b) {
        b.header("User-Agent", "repo-health-check/1.0")
                .timeout(Duration.ofSeconds(120));
        if (githubToken != null && !githubToken.isBlank()) {
            b.header("Authorization", "Bearer " + githubToken);
        }
        return b;
    }

    /** 小工具：构造 GET 请求。 */
    static final class RequestBuilder {
        static HttpRequest.Builder get(String url) {
            return HttpRequest.newBuilder(URI.create(url)).GET();
        }
    }

    /** 供兜底逻辑使用：常见默认分支候选。 */
    public static final List<String> CANDIDATE_BRANCHES = List.of("main", "master");
}
