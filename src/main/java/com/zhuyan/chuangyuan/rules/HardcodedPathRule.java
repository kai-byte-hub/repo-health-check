package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 硬编码路径识别：Windows 盘符路径、UNC 路径、/Users/xxx、/home/xxx、/root/ 等。
 * 注意：.github/ 下 CI 配置中的 /home/runner 为 GitHub Actions 运行时标准路径，予以豁免。
 */
@Component
public class HardcodedPathRule implements AnalysisRule {

    private static final int MAX_PER_FILE = 3;

    private record Pat(Pattern pattern, Severity severity, int deduction, String desc) {
    }

    private static final List<Pat> PATS = List.of(
            new Pat(Pattern.compile("\\b[A-Za-z]:\\\\[^\\s\"'<>|)*,;]{2,}"), Severity.MAJOR, 4,
                    "Windows 盘符绝对路径"),
            new Pat(Pattern.compile("\\\\\\\\[A-Za-z0-9._-]+\\\\[^\\s\"'<>|)*,;]{2,}"), Severity.MAJOR, 4,
                    "UNC 网络路径"),
            new Pat(Pattern.compile("/Users/[A-Za-z0-9._-]+"), Severity.MAJOR, 4,
                    "macOS 用户目录绝对路径"),
            new Pat(Pattern.compile("/home/[A-Za-z0-9._-]+"), Severity.MAJOR, 4,
                    "Linux 用户目录绝对路径"),
            new Pat(Pattern.compile("/root/[A-Za-z0-9._-]*"), Severity.MINOR, 2,
                    "/root 绝对路径"));

    @Override
    public String id() {
        return "hardcoded-path";
    }

    @Override
    public String name() {
        return "硬编码路径";
    }

    @Override
    public Category category() {
        return Category.HARDCODED_PATH;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        for (RepoFile f : snap.getFiles()) {
            if (!RuleSupport.scannable(f)) {
                continue;
            }
            List<String> lines = RuleSupport.readLines(snap, f);
            int hits = 0;
            int extra = 0;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                for (Pat pat : PATS) {
                    Matcher m = pat.pattern().matcher(line);
                    if (!m.find()) {
                        continue;
                    }
                    String hit = m.group();
                    // GitHub Actions 运行时路径豁免
                    if (f.path().startsWith(".github/") && hit.startsWith("/home/runner")) {
                        continue;
                    }
                    hits++;
                    if (hits > MAX_PER_FILE) {
                        extra++;
                        continue;
                    }
                    out.add(new Finding(id(), name(), Category.HARDCODED_PATH, pat.severity(),
                            f.path(), i + 1, RuleSupport.trimLine(line, 160),
                            pat.desc() + "：" + hit,
                            "改为相对路径或环境变量/配置项注入，避免绑定作者本机目录", pat.deduction()));
                }
            }
            if (extra > 0) {
                out.add(new Finding(id(), name(), Category.HARDCODED_PATH, Severity.MINOR,
                        f.path(), null, null,
                        "该文件另有 " + extra + " 处硬编码路径（已省略）",
                        "全文件排查绝对路径引用", 2));
            }
        }
        return out;
    }
}
