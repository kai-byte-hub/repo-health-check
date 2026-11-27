package com.zhuyan.chuangyuan.rules;

import com.zhuyan.chuangyuan.model.Category;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.RepoFile;
import com.zhuyan.chuangyuan.model.RepoSnapshot;
import com.zhuyan.chuangyuan.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 密钥与敏感信息风险：
 * 1) 文件名层：.env 入库、私钥/证书文件、凭据 JSON；
 * 2) 内容层：sk- / LTAI / AKID / AKIA / gh*_ token / 私钥头 / Bearer / key=value 形式密钥。
 * 报告中所有命中片段均打码输出。
 */
@Component
public class SecretRiskRule implements AnalysisRule {

    private static final int MAX_CONTENT_PER_FILE = 5;

    private static final Set<String> KEY_FILE_EXTS = Set.of("pem", "pfx", "p12", "jks", "keystore");
    private static final Set<String> KEY_FILE_NAMES = Set.of("id_rsa", "id_dsa", "id_ecdsa", "id_ed25519");
    private static final Set<String> CRED_NAMES = Set.of("credentials.json", "secrets.json", "service-account.json");

    private record Pat(Pattern pattern, int group, Severity severity, int deduction, String desc) {
    }

    private static final List<Pat> CONTENT_PATS = List.of(
            new Pat(Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----"), 0, Severity.CRITICAL, 15,
                    "私钥头（PrivateKey 头）"),
            new Pat(Pattern.compile("sk-[A-Za-z0-9]{20,}"), 0, Severity.CRITICAL, 12,
                    "sk- 形式 API Key（OpenAI/阿里云 DashScope 等）"),
            new Pat(Pattern.compile("LTAI[0-9A-Za-z]{12,}"), 0, Severity.CRITICAL, 12,
                    "阿里云 AccessKeyId（LTAI 前缀）"),
            new Pat(Pattern.compile("AKID[0-9A-Za-z]{13,}"), 0, Severity.CRITICAL, 12,
                    "腾讯云 SecretId（AKID 前缀）"),
            new Pat(Pattern.compile("AKIA[0-9A-Z]{16}"), 0, Severity.CRITICAL, 12,
                    "AWS AccessKeyId（AKIA 前缀）"),
            new Pat(Pattern.compile("gh[pousr]_[A-Za-z0-9]{36,}"), 0, Severity.CRITICAL, 12,
                    "GitHub Token（ghp_/gho_ 等前缀）"),
            new Pat(Pattern.compile("Bearer\\s+([A-Za-z0-9\\-_.=]{16,})"), 1, Severity.MAJOR, 8,
                    "Bearer Token"),
            new Pat(Pattern.compile("(?i)\\b(?:aws_secret_access_key|secret_key|secretkey|app_secret|"
                    + "client_secret|api_key|apikey|access_key_secret|password|passwd|db_password|"
                    + "access_token|auth_token|token)\\b\\s*[:=]\\s*[\"']([^\"']{8,})[\"']"), 1,
                    Severity.MAJOR, 8, "键值对形式的密钥/口令"));

    /** 键值对中视为占位符、不报警的值特征。 */
    private static final Pattern PLACEHOLDER = Pattern.compile(
            "(?i)(example|sample|placeholder|your|xxx+|changeme|dummy|fake|none|null|true|false|"
                    + "todo|replace|insert|enter|<|\\*|\\$\\{|\\{\\{|undefined)");

    @Override
    public String id() {
        return "secret-risk";
    }

    @Override
    public String name() {
        return "密钥与敏感信息";
    }

    @Override
    public Category category() {
        return Category.SECRET;
    }

    @Override
    public List<Finding> check(RepoSnapshot snap) {
        List<Finding> out = new ArrayList<>();
        for (RepoFile f : snap.getFiles()) {
            checkFileName(f, out);
            checkContent(snap, f, out);
        }
        return out;
    }

    private void checkFileName(RepoFile f, List<Finding> out) {
        String name = f.nameLower();
        boolean isEnv = name.equals(".env") || (name.startsWith(".env.")
                && !name.endsWith(".example") && !name.endsWith(".sample") && !name.endsWith(".template"));
        if (isEnv) {
            out.add(new Finding(id(), name(), Category.SECRET, Severity.CRITICAL, f.path(), null, null,
                    ".env 环境文件被提交入库",
                    "立即从仓库移除并加入 .gitignore，轮换其中全部凭据，改用 CI Secret 注入", 15));
        } else if (KEY_FILE_EXTS.contains(f.ext())) {
            out.add(new Finding(id(), name(), Category.SECRET, Severity.CRITICAL, f.path(), null, null,
                    "私钥/证书文件入库（." + f.ext() + "）",
                    "从仓库与 Git 历史中清除（git filter-repo），轮换对应密钥", 15));
        } else if (KEY_FILE_NAMES.contains(name)) {
            out.add(new Finding(id(), name(), Category.SECRET, Severity.CRITICAL, f.path(), null, null,
                    "SSH 私钥文件入库：" + f.path(),
                    "从仓库与 Git 历史中清除，轮换对应密钥", 15));
        } else if (CRED_NAMES.contains(name) || (name.startsWith("service-account") && name.endsWith(".json"))) {
            out.add(new Finding(id(), name(), Category.SECRET, Severity.MAJOR, f.path(), null, null,
                    "凭据文件入库：" + f.path(),
                    "确认是否包含真实凭据；改为模板文件（*.example）+ 环境变量注入", 8));
        }
    }

    private void checkContent(RepoSnapshot snap, RepoFile f, List<Finding> out) {
        if (!RuleSupport.scannable(f)) {
            return;
        }
        List<String> lines = RuleSupport.readLines(snap, f);
        int hits = 0;
        for (int i = 0; i < lines.size() && hits < MAX_CONTENT_PER_FILE; i++) {
            String line = lines.get(i);
            for (Pat pat : CONTENT_PATS) {
                Matcher m = pat.pattern().matcher(line);
                if (!m.find()) {
                    continue;
                }
                String token = pat.group() == 0 ? m.group() : m.group(1);
                if (pat.severity() == Severity.MAJOR && pat.group() == 1 && PLACEHOLDER.matcher(token).find()) {
                    continue; // 占位符值不报警
                }
                hits++;
                out.add(new Finding(id(), name(), Category.SECRET, pat.severity(),
                        f.path(), i + 1,
                        RuleSupport.trimLine(line, 160).replace(token, RuleSupport.mask(token)),
                        "疑似泄露：" + pat.desc() + "（" + RuleSupport.mask(token) + "）",
                        "确认是否为真实凭据；若是，立即轮换并从 Git 历史清除，改用环境变量/密钥管理服务",
                        pat.deduction()));
                break; // 每行只报首个命中模式，避免重复
            }
        }
    }
}
