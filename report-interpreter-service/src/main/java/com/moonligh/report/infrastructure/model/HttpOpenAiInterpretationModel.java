package com.moonligh.report.infrastructure.model;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.EvidenceItem;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationModel;

/**
 * OpenAI 兼容 chat completions 解读适配。仅产出草稿；失败抛 RuntimeException 供 Guard 重试。
 * 禁止把整份报告原文灌进 prompt。
 */
public final class HttpOpenAiInterpretationModel implements InterpretationModel {

    private final HttpClient httpClient;
    private final ReportProperties.Llm config;
    private final ObjectMapper json = new ObjectMapper();

    public HttpOpenAiInterpretationModel(HttpClient llmHttpClient, ReportProperties properties) {
        this.httpClient = llmHttpClient;
        this.config = properties.getInterpretation().getLlm();
    }

    /** 调用聊天接口并解析草稿。 */
    @Override
    public List<DraftBlock> generate(InterpretationContext context, int attempt) {
        String base = config.getBaseUrl();
        // 没配基址
        if (base == null || base.isBlank()) {
            throw new IllegalStateException("LLM base-url is blank");
        }
        // 调用模型接口
        try {
            ChatCompletionRequest request = new ChatCompletionRequest(
                    config.getModel(),
                    0,
                    config.getMaxCompletionTokens(),
                    List.of(
                            new ChatMessage("system", systemPrompt()),
                            new ChatMessage("user", userPrompt(context, attempt))));
            // 序列化请求
            byte[] payload = json.writeValueAsBytes(request);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(base) + "/v1/chat/completions"))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
            // 配了密钥才带上
            if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
                // 写入鉴权头
                builder.header("Authorization", "Bearer " + config.getApiKey());
            }
            // 调用聊天接口
            HttpResponse<InputStream> response =
                    httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            // 4xx 及以上按失败
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("LLM HTTP_" + response.statusCode());
            }
            // 反序列化响应
            ChatCompletionResponse body = json.readValue(response.body(), ChatCompletionResponse.class);
            return LlmDraftJson.parse(extractContent(body));
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException e) {
            throw new IllegalStateException("LLM TIMEOUT", e);
        } catch (InterruptedException e) {
            // 恢复中断标记
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM INTERRUPTED", e);
        } catch (IOException e) {
            throw new IllegalStateException("LLM IO_ERROR: " + e.getMessage(), e);
        }
    }

    /** 组装系统提示，只要求 JSON 草稿。 */
    private String systemPrompt() {
        return "You are a clinical report drafting assistant. Output ONLY JSON "
                + "{\"drafts\":[{\"blockId\":\"string\",\"claimType\":\"FACT|GUIDELINE\","
                + "\"indicatorCode\":\"string|null\",\"claimedStatus\":\"NORMAL|HIGH|LOW|CRITICAL|NONE\","
                + "\"claimedValue\":number|null,\"claimedUnit\":\"string|null\",\"text\":\"string\","
                + "\"evidenceIds\":[\"string\"]}]}. "
                + "Do not diagnose or prescribe. Do not change numeric values or criticality. "
                + "promptVersion=" + config.getPromptVersion() + ".";
    }

    /** 组装用户提示，只放事实和依据标识。 */
    private String userPrompt(InterpretationContext context, int attempt) {
        String facts = context.facts().stream().map(HttpOpenAiInterpretationModel::factLine)
                .collect(Collectors.joining("\n"));
        String evidence = context.evidence().stream().map(HttpOpenAiInterpretationModel::evidenceLine)
                .collect(Collectors.joining("\n"));
        return "promptVersion=" + config.getPromptVersion()
                + "\nattempt=" + attempt
                + "\nsafeNormalAllowed=" + context.safeNormalAllowed()
                + "\nfacts:\n" + (facts.isBlank() ? "(none)" : facts)
                + "\nallowedEvidenceIds:\n" + (evidence.isBlank() ? "(none)" : evidence);
    }

    /** 把一条指标事实收成一行。 */
    private static String factLine(IndicatorFact f) {
        return "- " + f.canonicalCode()
                + " value=" + (f.value() == null ? "" : f.value().toPlainString())
                + " unit=" + (f.unit() == null ? "" : f.unit())
                + " ref=" + (f.reference() == null ? "" : f.reference().name())
                + " critical=" + f.critical();
    }

    /** 把一条依据收成一行。 */
    private static String evidenceLine(EvidenceItem e) {
        return "- id=" + e.evidenceId() + " indicator=" + e.indicatorCode();
    }

    /** 取出第一条回复正文。 */
    private static String extractContent(ChatCompletionResponse body) {
        // 没有选项
        if (body == null || body.choices() == null || body.choices().isEmpty()) {
            throw new IllegalArgumentException("EMPTY_RESPONSE");
        }
        ChatMessage message = body.choices().get(0).message();
        // 正文为空
        if (message == null || message.content() == null || message.content().isBlank()) {
            throw new IllegalArgumentException("EMPTY_CONTENT");
        }
        return message.content();
    }

    /** 去掉基址末尾斜线。 */
    private static String trimSlash(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** 聊天补全请求。 */
    public record ChatCompletionRequest(
            /** 模型名 */
            String model,
            /** 温度 */
            double temperature,
            /** 最大令牌数 */
            int max_tokens,
            /** 消息列表 */
            List<ChatMessage> messages) {
    }

    /** 聊天补全响应。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatCompletionResponse(
            /** 选项 */
            List<ChatChoice> choices) {
    }

    /** 一条补全选项。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatChoice(
            /** 回复消息 */
            ChatMessage message) {
    }

    /** 一条聊天消息。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatMessage(
            /** 角色 */
            String role,
            /** 正文 */
            String content) {
        public ChatMessage(String content) {
            this(null, content);
        }
    }
}
