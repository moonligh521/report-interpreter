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

    @Override
    public List<DraftBlock> generate(InterpretationContext context, int attempt) {
        String base = config.getBaseUrl();
        if (base == null || base.isBlank()) {
            throw new IllegalStateException("LLM base-url is blank");
        }
        try {
            ChatCompletionRequest request = new ChatCompletionRequest(
                    config.getModel(),
                    0,
                    config.getMaxCompletionTokens(),
                    List.of(
                            new ChatMessage("system", systemPrompt()),
                            new ChatMessage("user", userPrompt(context, attempt))));
            byte[] payload = json.writeValueAsBytes(request);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(trimSlash(base) + "/v1/chat/completions"))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
            if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
                builder.header("Authorization", "Bearer " + config.getApiKey());
            }
            HttpResponse<InputStream> response =
                    httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("LLM HTTP_" + response.statusCode());
            }
            ChatCompletionResponse body = json.readValue(response.body(), ChatCompletionResponse.class);
            return LlmDraftJson.parse(extractContent(body));
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException e) {
            throw new IllegalStateException("LLM TIMEOUT", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM INTERRUPTED", e);
        } catch (IOException e) {
            throw new IllegalStateException("LLM IO_ERROR: " + e.getMessage(), e);
        }
    }

    private String systemPrompt() {
        return "You are a clinical report drafting assistant. Output ONLY JSON "
                + "{\"drafts\":[{\"blockId\":\"string\",\"claimType\":\"FACT|GUIDELINE\","
                + "\"indicatorCode\":\"string|null\",\"claimedStatus\":\"NORMAL|HIGH|LOW|CRITICAL|NONE\","
                + "\"claimedValue\":number|null,\"claimedUnit\":\"string|null\",\"text\":\"string\","
                + "\"evidenceIds\":[\"string\"]}]}. "
                + "Do not diagnose or prescribe. Do not change numeric values or criticality. "
                + "promptVersion=" + config.getPromptVersion() + ".";
    }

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

    private static String factLine(IndicatorFact f) {
        return "- " + f.canonicalCode()
                + " value=" + (f.value() == null ? "" : f.value().toPlainString())
                + " unit=" + (f.unit() == null ? "" : f.unit())
                + " ref=" + (f.reference() == null ? "" : f.reference().name())
                + " critical=" + f.critical();
    }

    private static String evidenceLine(EvidenceItem e) {
        return "- id=" + e.evidenceId() + " indicator=" + e.indicatorCode();
    }

    private static String extractContent(ChatCompletionResponse body) {
        if (body == null || body.choices() == null || body.choices().isEmpty()) {
            throw new IllegalArgumentException("EMPTY_RESPONSE");
        }
        ChatMessage message = body.choices().get(0).message();
        if (message == null || message.content() == null || message.content().isBlank()) {
            throw new IllegalArgumentException("EMPTY_CONTENT");
        }
        return message.content();
    }

    private static String trimSlash(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public record ChatCompletionRequest(
            String model,
            double temperature,
            int max_tokens,
            List<ChatMessage> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatCompletionResponse(List<ChatChoice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatChoice(ChatMessage message) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatMessage(String role, String content) {
        public ChatMessage(String content) {
            this(null, content);
        }
    }
}
