package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * 规则扫描公共工具：可扫描性判断、文本读取、敏感片段打码。
 */
public final class RuleSupport {

    /** 单文件扫描上限（512KB），超过跳过内容扫描。 */
    public static final long MAX_SCAN_BYTES = 512 * 1024L;
    private static final int MAX_LINES = 20000;

    private static final Set<String> BINARY_EXTS = Set.of(
            "png", "jpg", "jpeg", "gif", "ico", "webp", "bmp", "jar", "class", "zip", "gz", "tgz",
            "tar", "war", "ear", "exe", "dll", "so", "dylib", "bin", "dat", "db", "sqlite", "woff",
            "woff2", "ttf", "eot", "otf", "pdf", "mp3", "mp4", "avi", "mov", "iso", "img", "ds_store");

    private static final Set<String> LOCK_NAMES = Set.of(
            "package-lock.json", "yarn.lock", "pnpm-lock.yaml", "composer.lock", "cargo.lock",
            "poetry.lock", "go.sum", "gemfile.lock", "pipfile.lock");

    private RuleSupport() {
    }

    /** 是否参与内容扫描：排除二进制、锁文件、压缩产物与超大文件。 */
    public static boolean scannable(RepoFile f) {
        if (f.size() > MAX_SCAN_BYTES) {
            return false;
        }
        String name = f.nameLower();
        if (LOCK_NAMES.contains(name) || name.endsWith(".min.js") || name.endsWith(".min.css")) {
            return false;
        }
        return !BINARY_EXTS.contains(f.ext());
    }

    /** 读取文件行内容；不可扫描或读取失败返回空列表。 */
    public static List<String> readLines(RepoSnapshot snap, RepoFile f) {
        if (!scannable(f)) {
            return List.of();
        }
        Path p = snap.getRoot().resolve(f.path());
        if (!Files.isRegularFile(p)) {
            return List.of(); // 超大文件只登记未落盘
        }
        try {
            byte[] bytes = Files.readAllBytes(p);
            if (looksBinary(bytes)) {
                return List.of();
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            String[] parts = text.split("\r?\n", MAX_LINES);
            return List.of(parts);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean looksBinary(byte[] bytes) {
        int n = Math.min(bytes.length, 4096);
        for (int i = 0; i < n; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    /** 敏感 token 打码：保留前 4 后 4 位。 */
    public static String mask(String token) {
        if (token == null) {
            return "";
        }
        if (token.length() <= 12) {
            return token.charAt(0) + "****";
        }
        return token.substring(0, 4) + "****" + token.substring(token.length() - 4);
    }

    /** 行内容截断，避免报告过大。 */
    public static String trimLine(String line, int max) {
        String s = line.strip();
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
