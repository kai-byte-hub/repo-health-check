package com.zhuyan.chuangyuan.rules;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 启动脚本/运行入口完整性：Makefile、Docker、Procfile、mvnw/gradlew、shell 脚本、npm scripts 等。
 */
@Component
public class StartupScriptRule implements AnalysisRule {

    private static final Set<String> ENTRY_NAMES = Set.of(
            "makefile", "gnumakefile", "justfile", "taskfile.yml", "dockerfile", "containerfile",
            "docker-compose.yml", "docker-compose.yaml", "compose.yml", "compose.yaml",
            "procfile", "mvnw", "gradlew", "setup.py", "manage.py");

    private static final Set<String> NPM_START_SCRIPTS = Set.of("start", "dev", "serve");

    @Override
    public String id() {
        return "startup-script";
    }

    @Override
    public String name() {
        return "启动脚本完整性";
    }

    @Override
    public Category category() {
        return Category.COMPLETENESS;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        List<String> entries = new ArrayList<>();
        for (RepoFile f : snap.getFiles()) {
            String name = f.nameLower();
            if (ENTRY_NAMES.contains(name) || f.ext().equals("sh")) {
                entries.add(f.path());
            }
            if (name.equals("package.json")) {
                entries.addAll(npmStartScripts(snap, f));
            }
        }
        if (entries.isEmpty()) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MAJOR, null, null, null,
                    "未发现启动脚本 / 容器化配置 / 任务入口（Makefile、Dockerfile、*.sh、npm scripts 等）",
                    "提供一键启动方式（脚本或容器镜像），并在 README 中说明", 10));
            return out;
        }
        entries.stream().distinct().limit(6).forEach(p -> out.add(new Finding(id(), name(),
                Category.COMPLETENESS, Severity.INFO, p, null, null,
                "运行入口：" + p, null, 0)));
        return out;
    }

    private List<String> npmStartScripts(RepoSnapshot snap, RepoFile f) {
        List<String> hits = new ArrayList<>();
        try {
            String text = String.join("\n", RuleSupport.readLines(snap, f));
            JsonNode scripts = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(text).path("scripts");
            NPM_START_SCRIPTS.forEach(s -> {
                if (scripts.has(s)) {
                    hits.add(f.path() + "#scripts." + s);
                }
            });
        } catch (Exception ignored) {
            // package.json 解析失败不阻断体检
        }
        return hits;
    }
}
