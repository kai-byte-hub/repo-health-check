package com.zhuyan.chuangyuan.model;

/**
 * 单条检测发现。deduction 为该发现在其维度内的扣分值（INFO 为 0）。
 * snippet 中的敏感内容在生成时已打码。
 */
public record Finding(
        String ruleId,
        String ruleName,
        Category category,
        Severity severity,
        String filePath,
        Integer line,
        String snippet,
        String message,
        String suggestion,
        int deduction) {
}
