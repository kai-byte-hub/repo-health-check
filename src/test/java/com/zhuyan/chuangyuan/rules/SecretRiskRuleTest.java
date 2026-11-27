package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretRiskRuleTest {

    private static final String FAKE_KEY = "sk-0123456789abcdef0123456789abcdef";

    @TempDir
    Path dir;

    @Test
    void detectsEnvFileKeysAndMasksOutput() {
        TestFixtures.write(dir, ".env", "DB_PASSWORD=real-secret-value\n");
        TestFixtures.write(dir, ".env.example", "DB_PASSWORD=placeholder\n");
        TestFixtures.write(dir, "app.py", "api_key = \"" + FAKE_KEY + "\"\n");
        TestFixtures.write(dir, "docs.md", "password = \"your_password_here\"\n");
        TestFixtures.write(dir, "server.pem", "-----BEGIN RSA PRIVATE KEY-----\nMIIB\n");

        RepoSnapshot snap = TestFixtures.fromDir(dir);
        List<Finding> findings = new SecretRiskRule().check(snap);

        assertTrue(findings.stream().anyMatch(f -> f.filePath().equals(".env")
                && f.severity() == Severity.CRITICAL), ".env 入库应报危急");
        assertFalse(findings.stream().anyMatch(f -> f.filePath() != null && f.filePath().equals(".env.example")),
                ".env.example 不应报警");
        assertTrue(findings.stream().anyMatch(f -> f.filePath().equals("server.pem")
                && f.severity() == Severity.CRITICAL), "私钥文件应报危急");

        Finding key = findings.stream()
                .filter(f -> "app.py".equals(f.filePath()))
                .findFirst().orElseThrow();
        assertEquals(Severity.CRITICAL, key.severity());
        assertFalse(key.snippet().contains(FAKE_KEY), "报告中的密钥必须打码");
        assertTrue(key.snippet().contains("sk-0****cdef"), "打码应保留前 4 后 4 位");

        assertFalse(findings.stream().anyMatch(f -> "docs.md".equals(f.filePath())),
                "占位符口令不应误报");
    }

    @Test
    void detectsKeyValueSecretsButNotPlaceholders() {
        TestFixtures.write(dir, "config.yaml",
                "client_secret: \"ab12cd34ef56gh78\"\ntoken: \"${TOKEN_FROM_ENV}\"\n");
        RepoSnapshot snap = TestFixtures.fromDir(dir);
        List<Finding> findings = new SecretRiskRule().check(snap);
        assertEquals(1, findings.size(), "仅真实值报警，环境变量占位符不报");
    }
}
