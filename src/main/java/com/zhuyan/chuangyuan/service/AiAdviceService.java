package com.zhuyan.chuangyuan.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhuyan.chuangyuan.model.AiAdvice;
import com.zhuyan.chuangyuan.model.AnalysisReport;
import com.zhuyan.chuangyuan.model.Finding;
import com.zhuyan.chuangyuan.model.Severity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * AI 接入建议：调用阿里云 DashScope（OpenAI 兼容协议）生成整改建议。
 * 无 Key / 调用失败时自动降级为规则化建议，保证报告永远完整。
 */
@Service
public class AiAdviceService {

    private static final Logger log = LoggerFactory.getLogger(AiAdviceService.class);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper json = new ObjectMapper();

    @Value("${ai.enabled:true}")
    private boolean enabled;
    @Value("${ai.model:qwen-plus}")
    private String model;
    @Value("${ai.base-url:https://dashscope.aliyuncs.com/compatible-mode/v1}")
    private String baseUrl;
    @Value("${ai.api-key:}")
    private String apiKey;

    public AiAdvice advise(AnalysisReport report) {
        String key = resolveKey();
        if (!enabled || key.isBlank()) {
            return new AiAdvice(false, "DISABLED", model, ruleAdvice(report));
        }
        try {
            return new AiAdvice(true, "AI", model, callModel(key, report));
        } catch (Exception e) {
            log.warn("AI 建议调用失败，降级为规则建议：{}", e.getMessage());
            return new AiAdvice(true, "RULE_FALLBACK", model,
                    "（AI 服务暂不可用：" + e.getMessage() + "，以下为规则化建议）\n" + ruleAdvice(report));
        }
    }

    private String resolveKey() {
        if (apiKey != null && !apiKey.isBlank()) {
            return apiKey;
        }
        String env = System.getenv("DASHSCOPE_API_KEY");
        return env == null ? "" : env;
    }

    private String callModel(String key, AnalysisReport report) throws Exception {
        ObjectNode body = json.createObjectNode();
        body.put("model", model);
        body.put("temperature", 0.3);
        body.put("max_tokens", 900);
        ArrayNode messages = body.putArray("messages");
        ObjectNode sys = messages.addObject();
        sys.put("role", "system");
        sys.put("content", "你是资深平台工程专家，负责评估代码仓库的接入就绪度。"
                + "请基于体检结果用中文 Markdown 输出，不超过 300 字，包含三部分："
                + "## 总体评价、## 主要风险、## 接入建议。不要复述分数计算过程，不要编造报告中不存在的文件。"
                + "重要：维度得分等于满分表示该维度未发现问题，禁止将其描述为风险；"
                + "主要风险只能来自发现列表中的条目。");
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", json.writeValueAsString(summaryOf(report)));

        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("DashScope HTTP " + resp.statusCode());
        }
        JsonNode content = json.readTree(resp.body())
                .path("choices").path(0).path("message").path("content");
        if (content.isMissingNode() || content.asText().isBlank()) {
            throw new IllegalStateException("DashScope 返回内容为空");
        }
        return content.asText();
    }

    /** 喂给模型的体检摘要（敏感片段已在 Finding 生成时打码）。 */
    private Map<String, Object> summaryOf(AnalysisReport r) {
        List<Map<String, Object>> findings = r.getFindings().stream()
                .sorted(Comparator.comparingInt((Finding f) -> f.severity().getLevel()).reversed())
                .limit(30)
                .map(f -> Map.<String, Object>of(
                        "维度", f.category().getLabel(),
                        "等级", f.severity().getLabel(),
                        "文件", f.filePath() == null ? "-" : f.filePath(),
                        "行", f.line() == null ? -1 : f.line(),
                        "描述", f.message()))
                .toList();
        return Map.of(
                "仓库", r.getOwner() + "/" + r.getRepo(),
                "总分", r.getScore(),
                "等级", r.getGrade() + "（" + r.getGradeLabel() + "）",
                "文件数", r.getFileCount(),
                "维度得分", r.getCategories().stream()
                        .map(c -> Map.of("维度", c.label(), "得分", c.score(), "满分", c.weight()))
                        .toList(),
                "发现", findings);
    }

    /** 规则化兜底建议：按严重度取 Top 风险逐条给整改动作。 */
    private String ruleAdvice(AnalysisReport r) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 总体评价\n");
        sb.append("接入就绪度 ").append(r.getScore()).append(" 分（")
                .append(r.getGrade()).append(" 级：").append(r.getGradeLabel()).append("）。\n");
        sb.append("\n## 主要风险\n");
        List<Finding> risks = r.getFindings().stream()
                .filter(f -> f.severity().getLevel() >= Severity.MINOR.getLevel())
                .sorted(Comparator.comparingInt((Finding f) -> f.severity().getLevel()).reversed())
                .limit(8)
                .toList();
        if (risks.isEmpty()) {
            sb.append("未发现明显风险，仓库文档与配置较为完备。\n");
        } else {
            risks.forEach(f -> sb.append("- 【").append(f.severity().getLabel()).append("】")
                    .append(f.message())
                    .append(f.filePath() == null ? "" : "（" + f.filePath() + "）")
                    .append('\n'));
        }
        sb.append("\n## 接入建议\n");
        risks.stream().limit(5)
                .forEach(f -> sb.append("- ").append(f.suggestion() == null ? f.message() : f.suggestion()).append('\n'));
        if (risks.isEmpty()) {
            sb.append("- 可直接接入；建议补充 CI 与版本标签以便后续跟踪。\n");
        }
        return sb.toString();
    }
}
