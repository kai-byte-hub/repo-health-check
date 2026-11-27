package com.zhuyan.chuangyuan.model;

/**
 * AI 接入建议。source: AI（大模型生成）/ RULE_FALLBACK（AI 不可用时的规则兜底）/ DISABLED。
 */
public record AiAdvice(boolean enabled, String source, String model, String content) {
}
