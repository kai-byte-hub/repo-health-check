package com.zhuyan.chuangyuan.model;

import java.util.List;

/**
 * 单个维度的得分：score = max(0, weight - 累计扣分)。highlights 为该维度的正向提示。
 */
public record CategoryScore(
        Category category,
        String label,
        int weight,
        int score,
        List<String> highlights) {
}
