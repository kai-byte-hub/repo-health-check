package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardcodedPathRuleTest {

    @TempDir
    Path dir;

    @Test
    void detectsHardcodedPathsAndExemptsCiRunner() {
        TestFixtures.write(dir, "src/loader.py",
                "DATA = \"C:\\Users\\alice\\dataset\"\nHOME = \"/home/bob/work\"\n");
        TestFixtures.write(dir, ".github/workflows/ci.yml",
                "run: cd /home/runner/work/repo/repo && make test\n");
        TestFixtures.write(dir, "Dockerfile", "WORKDIR /root/app\n");

        RepoSnapshot snap = TestFixtures.fromDir(dir);
        List<Finding> findings = new HardcodedPathRule().check(snap);

        assertTrue(findings.stream().anyMatch(f -> f.message().contains("Windows 盘符绝对路径")),
                "应识别 Windows 盘符路径");
        assertTrue(findings.stream().anyMatch(f -> f.message().contains("Linux 用户目录绝对路径")
                && f.filePath().equals("src/loader.py")), "应识别 /home/xxx 路径");
        assertFalse(findings.stream().anyMatch(f -> f.message().contains("/home/runner")),
                "GitHub Actions 运行时路径应豁免");
        assertTrue(findings.stream().anyMatch(f -> f.severity() == Severity.MINOR
                && f.message().contains("/root 绝对路径")), "/root 应报轻微");
    }
}
