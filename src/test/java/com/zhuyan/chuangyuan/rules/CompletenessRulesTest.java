package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompletenessRulesTest {

    @TempDir
    Path dir;

    @Test
    void emptyRepoReportsMissingEverything() {
        TestFixtures.write(dir, "main.py", "print('hi')\n");
        RepoSnapshot snap = TestFixtures.fromDir(dir);

        List<Finding> readme = new ReadmeRule().check(snap);
        assertEquals(1, readme.size());
        assertEquals(Severity.MAJOR, readme.get(0).severity());

        assertEquals(Severity.MAJOR, new DependencyManifestRule().check(snap).get(0).severity());
        assertEquals(Severity.MAJOR, new StartupScriptRule().check(snap).get(0).severity());
        assertTrue(new WindowsScriptRule().check(snap).isEmpty());
    }

    @Test
    void healthyRepoGetsInfoOnlyAndWindowsScriptFlagged() {
        TestFixtures.write(dir, "README.md", "# Demo\n\n" + "这是一个演示项目。".repeat(30)
                + "\n\n## Installation\n\nnpm install\n\n## 运行\n\nnpm start\n");
        TestFixtures.write(dir, "package.json",
                "{\"name\":\"demo\",\"scripts\":{\"start\":\"node server.js\"}}\n");
        TestFixtures.write(dir, "package-lock.json", "{\"lockfileVersion\":3}\n");
        TestFixtures.write(dir, "start.sh", "#!/bin/sh\nnode server.js\n");
        TestFixtures.write(dir, "build.bat", "@echo off\nnpm run build\n");

        RepoSnapshot snap = TestFixtures.fromDir(dir);

        List<Finding> readme = new ReadmeRule().check(snap);
        assertTrue(readme.stream().allMatch(f -> f.severity() == Severity.INFO),
                "健康 README 不应扣分：" + readme);
        assertTrue(new DependencyManifestRule().check(snap).stream()
                .allMatch(f -> f.severity() == Severity.INFO), "依赖清单齐备不应扣分");
        assertTrue(new StartupScriptRule().check(snap).stream()
                .allMatch(f -> f.severity() == Severity.INFO), "启动入口齐备不应扣分");

        List<Finding> win = new WindowsScriptRule().check(snap);
        assertEquals(1, win.size());
        assertEquals(Category.PORTABILITY, win.get(0).category());
        assertEquals("build.bat", win.get(0).filePath());
    }
}
