package com.zhuyan.chuangyuan.fetch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RepoUrlParserTest {

    @Test
    void parsesAllSupportedForms() {
        assertEquals("owner/repo", RepoUrlParser.parse("https://github.com/owner/repo").fullName());
        assertEquals("owner/repo", RepoUrlParser.parse("github.com/owner/repo").fullName());
        assertEquals("owner/repo", RepoUrlParser.parse("owner/repo").fullName());
        assertEquals("owner/repo", RepoUrlParser.parse("https://github.com/owner/repo.git").fullName());
        assertEquals("owner/repo",
                RepoUrlParser.parse("https://github.com/owner/repo/tree/main/src").fullName());
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> RepoUrlParser.parse(""));
        assertThrows(IllegalArgumentException.class, () -> RepoUrlParser.parse("随便写点啥"));
        assertThrows(IllegalArgumentException.class, () -> RepoUrlParser.parse("https://gitlab.com/a/b"));
    }
}
