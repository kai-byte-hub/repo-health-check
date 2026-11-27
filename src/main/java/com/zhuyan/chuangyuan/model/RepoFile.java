package com.zhuyan.chuangyuan.model;

/**
 * 仓库内单个文件（相对路径，斜杠分隔）。
 */
public record RepoFile(String path, long size) {

    public String name() {
        int idx = path.lastIndexOf('/');
        return idx < 0 ? path : path.substring(idx + 1);
    }

    public String nameLower() {
        return name().toLowerCase();
    }

    public String ext() {
        String n = name();
        int idx = n.lastIndexOf('.');
        return idx < 0 || idx == n.length() - 1 ? "" : n.substring(idx + 1).toLowerCase();
    }
}
