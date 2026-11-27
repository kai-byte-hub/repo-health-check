package com.zhuyan.chuangyuan.rules;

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
 * 依赖清单完整性：识别主流生态的依赖声明文件，并检查 Node 依赖是否锁定版本。
 */
@Component
public class DependencyManifestRule implements AnalysisRule {

    private static final Set<String> MANIFEST_NAMES = Set.of(
            "package.json", "pom.xml", "build.gradle", "build.gradle.kts", "requirements.txt",
            "pyproject.toml", "pipfile", "environment.yml", "go.mod", "cargo.toml", "composer.json",
            "gemfile", "build.sbt", "mix.exs", "pubspec.yaml", "package.swift", "cmakelists.txt");

    private static final Set<String> MANIFEST_EXTS = Set.of("csproj", "fsproj", "vbproj");

    private static final Set<String> NODE_LOCKS = Set.of("package-lock.json", "yarn.lock", "pnpm-lock.yaml");

    @Override
    public String id() {
        return "dependency-manifest";
    }

    @Override
    public String name() {
        return "依赖清单完整性";
    }

    @Override
    public Category category() {
        return Category.COMPLETENESS;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        List<RepoFile> manifests = snap.getFiles().stream()
                .filter(f -> MANIFEST_NAMES.contains(f.nameLower()) || MANIFEST_EXTS.contains(f.ext()))
                .toList();
        if (manifests.isEmpty()) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MAJOR, null, null, null,
                    "未识别到依赖清单（package.json / pom.xml / requirements.txt / go.mod 等）",
                    "补充依赖声明文件，否则接入方无法还原运行环境", 15));
            return out;
        }
        manifests.stream().limit(5).forEach(f -> out.add(new Finding(id(), name(),
                Category.COMPLETENESS, Severity.INFO, f.path(), null, null,
                "依赖清单：" + f.path(), null, 0)));
        boolean hasPackageJson = manifests.stream().anyMatch(f -> f.nameLower().equals("package.json"));
        boolean hasLock = snap.getFiles().stream().anyMatch(f -> NODE_LOCKS.contains(f.nameLower()));
        if (hasPackageJson && !hasLock) {
            out.add(new Finding(id(), name(), Category.COMPLETENESS, Severity.MINOR, "package.json", null, null,
                    "Node 依赖未锁定版本（缺少 package-lock.json / yarn.lock / pnpm-lock.yaml）",
                    "提交锁文件以保证接入方依赖版本可复现", 3));
        }
        return out;
    }
}
