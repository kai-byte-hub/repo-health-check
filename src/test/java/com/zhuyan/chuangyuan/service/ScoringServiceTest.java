package com.zhuyan.chuangyuan.service;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringServiceTest {

    private final ScoringService scoring = new ScoringService();

    @Test
    void noFindingsGetsFullScore() {
        ScoringService.Result r = scoring.score(List.of());
        assertEquals(100, r.total());
        assertEquals("A", r.grade());
    }

    @Test
    void deductionsApplyPerCategory() {
        Finding f = new Finding("hardcoded-path", "硬编码路径", Category.HARDCODED_PATH,
                Severity.MAJOR, "a.py", 1, null, "msg", null, 4);
        ScoringService.Result r = scoring.score(List.of(f));
        assertEquals(96, r.total());
        assertEquals(16, r.categories().stream()
                .filter(c -> c.category() == Category.HARDCODED_PATH)
                .findFirst().orElseThrow().score());
    }

    @Test
    void criticalSecretCapsTotalScore() {
        Finding f = new Finding("secret-risk", "密钥", Category.SECRET,
                Severity.CRITICAL, ".env", null, null, ".env 入库", null, 15);
        ScoringService.Result r = scoring.score(List.of(f));
        assertEquals(45, r.total(), "危急敏感信息应封顶 45 分");
        assertEquals("D", r.grade());
    }
}
