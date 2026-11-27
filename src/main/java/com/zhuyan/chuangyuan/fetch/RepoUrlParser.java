package com.zhuyan.chuangyuan.fetch;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析用户输入的仓库地址，支持：
 * https://github.com/owner/repo 、 github.com/owner/repo 、 owner/repo 、
 * 带 .git 后缀、带 /tree/branch/... 子路径等形态。
 */
public final class RepoUrlParser {

    private static final Pattern URL_FORM = Pattern.compile(
            "(?:https?://)?(?:www\\.)?github\\.com/([\\w.-]+)/([\\w.-]+?)(?:\\.git)?(?:[/?#].*)?$");
    private static final Pattern SHORT_FORM = Pattern.compile("^([\\w.-]+)/([\\w.-]+?)(?:\\.git)?/?$");

    private RepoUrlParser() {
    }

    public record Ref(String owner, String repo) {
        public String fullName() {
            return owner + "/" + repo;
        }
    }

    public static Ref parse(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("仓库链接不能为空");
        }
        String s = input.trim();
        Matcher m = URL_FORM.matcher(s);
        if (m.find()) {
            return validate(m.group(1), m.group(2));
        }
        m = SHORT_FORM.matcher(s);
        if (m.find()) {
            return validate(m.group(1), m.group(2));
        }
        throw new IllegalArgumentException("无法识别的仓库链接，请输入 GitHub 公开仓库地址，如 https://github.com/owner/repo");
    }

    private static Ref validate(String owner, String repo) {
        if (owner.isBlank() || repo.isBlank() || owner.equals(".") || repo.equals(".")) {
            throw new IllegalArgumentException("仓库链接格式不正确：" + owner + "/" + repo);
        }
        return new Ref(owner, repo);
    }
}
