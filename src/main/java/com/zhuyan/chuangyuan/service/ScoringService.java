package com.zhuyan.chuangyuan.service;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.CategoryScore;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 评分模型：可解释的扣分制。
 * 维度得分 = max(0, 权重 - 维度内累计扣分)；总分 = 各维度得分之和。
 * 存在危急级敏感信息（.env 入库 / 私钥 / 明文 Key）时总分封顶 45，直接判为高风险。
 */
@Service
public class ScoringService {

    public record Result(int total, String grade, String gradeLabel, List<CategoryScore> categories) {
    }

    public Result score(List<Finding> findings) {
        List<CategoryScore> categories = new ArrayList<>();
        int total = 0;
        for (Category c : Category.values()) {
            int deduction = findings.stream()
                    .filter(f -> f.category() == c)
                    .mapToInt(Finding::deduction)
                    .sum();
            List<String> highlights = findings.stream()
                    .filter(f -> f.category() == c && f.severity() == Severity.INFO)
                    .map(Finding::message)
                    .limit(6)
                    .toList();
            int score = Math.max(0, c.getWeight() - deduction);
            total += score;
            categories.add(new CategoryScore(c, c.getLabel(), c.getWeight(), score, highlights));
        }
        boolean criticalSecret = findings.stream()
                .anyMatch(f -> f.category() == Category.SECRET && f.severity() == Severity.CRITICAL);
        if (criticalSecret) {
            total = Math.min(total, 45);
        }
        String grade;
        String label;
        if (total >= 85) {
            grade = "A";
            label = "优秀 · 具备接入条件";
        } else if (total >= 70) {
            grade = "B";
            label = "良好 · 小幅整改后可接入";
        } else if (total >= 50) {
            grade = "C";
            label = "一般 · 建议先整改关键问题";
        } else {
            grade = "D";
            label = "高风险 · 不建议直接接入";
        }
        return new Result(total, grade, label, categories);
    }
}
