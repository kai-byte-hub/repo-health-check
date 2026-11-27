package com.zhuyan.chuangyuan.model;

/**
 * 体检维度（与题目四类检测一一对应），每个维度带满分权重。
 */
public enum Category {
    COMPLETENESS("文档与配置完整性", 40),
    PORTABILITY("跨平台性（Windows 专用脚本）", 15),
    HARDCODED_PATH("硬编码路径风险", 20),
    SECRET("密钥与敏感信息风险", 25);

    private final String label;
    private final int weight;

    Category(String label, int weight) {
        this.label = label;
        this.weight = weight;
    }

    public String getLabel() {
        return label;
    }

    public int getWeight() {
        return weight;
    }
}
