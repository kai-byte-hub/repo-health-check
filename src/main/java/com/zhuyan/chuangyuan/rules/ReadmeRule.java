package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * README 完整性：是否存在、内容是否充分、是否含安装/运行章节。
 */
@Component
public class ReadmeRule implements AnalysisRule {

    private static final Set<String> README_NAMES = Set.of(
            "readme.md", "readme.markdown", "readme.rst", "readme.txt", "readme");

    private static final Pattern SECTION = Pattern.compile(
            "(?im)^\\s{0,3}(?:#{1,6}\\s*|\\*\\*)?(?:install|installation|setup|run|running|usage|"
                    + "getting\\s+started|quick\\s*start|build|deploy|deployment|启动|安装|运行|使用|快速开始|构建|部署)"
                    + "(?:\\*\\*)?(?:[\\s:：].*)?$");

    @Override
    public String id() {
        return "readme";
    }

    @Override
    public String name() {
        return "README 完整性";
    }

    @Override
    public Category category() {
        return Category.COMPLETENESS;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        Optional<RepoFile> readme = snap.getFiles().stream()
                .filter(f -> README_NAMES.contains(f.nameLower()))
                .min((a, b) -> Integer.compare(depth(a.path()), depth(b.path())));
        if (readme.isEmpty()) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MAJOR, null, null, null,
                    "仓库缺少 README 文档",
                    "补充 README.md，至少包含项目简介、依赖安装与运行步骤", 15));
            return out;
        }
        RepoFile f = readme.get();
        String content = String.join("\n", RuleSupport.readLines(snap, f));
        int len = content.strip().length();
        if (len < 200) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MINOR, f.path(), null, null,
                    "README 内容过短（" + len + " 字符），信息量不足",
                    "补充项目背景、安装与运行说明、目录结构等章节", 8));
        } else {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.INFO, f.path(), null, null,
                    "README 存在且内容充分（" + len + " 字符）", null, 0));
        }
        if (len >= 200 && SECTION.matcher(content).results().limit(1).count() == 0) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MINOR, f.path(), null, null,
                    "README 缺少安装/运行说明章节",
                    "增加 Installation / Usage / 安装 / 运行 等章节，降低接入成本", 4));
        }
        return out;
    }

    private int depth(String path) {
        return (int) path.chars().filter(c -> c == '/').count();
    }
}
