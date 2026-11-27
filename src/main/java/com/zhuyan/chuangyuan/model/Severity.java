package com.zhuyan.chuangyuan.model;

/**
 * 风险严重等级。
 */
public enum Severity {
    INFO("提示", 0),
    MINOR("轻微", 1),
    MAJOR("严重", 2),
    CRITICAL("危急", 3);

    private final String label;
    private final int level;

    Severity(String label, int level) {
        this.label = label;
        this.level = level;
    }

    public String getLabel() {
        return label;
    }

    public int getLevel() {
        return level;
    }
}
