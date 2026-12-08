package com.moonligh.report.infrastructure.critical;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.critical.CriticalNotificationMessage;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.domain.critical.DeliveryResult;

/**
 * HTTP 危急通知通道：POST base-url，按 idempotencyKey 幂等。日志仅 outboxId / status / errorCode。
 */
public final class HttpCriticalNotificationSender implements CriticalNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(HttpCriticalNotificationSender.class);

    private final HttpClient httpClient;
    private final ReportProperties.Critical.Http config;
    private final ObjectMapper json = new ObjectMapper();

    public HttpCriticalNotificationSender(HttpClient criticalNotifyHttpClient, ReportProperties properties) {
        this.httpClient = criticalNotifyHttpClient;
        this.config = properties.getCritical().getHttp();
    }

    @Override
    public DeliveryResult send(CriticalNotificationMessage message) {
        try {
            byte[] payload = json.writeValueAsBytes(message);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(notifyUri(config.getBaseUrl()))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", message.idempotencyKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), status, (String) null);
                return DeliveryResult.ok();
            }
            String errorCode = "HTTP_" + status;
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), status, errorCode);
            return DeliveryResult.failed(errorCode);
        } catch (java.net.http.HttpTimeoutException e) {
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_TIMEOUT");
            return DeliveryResult.failed("HTTP_TIMEOUT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_ERROR");
            return DeliveryResult.failed("HTTP_ERROR");
        } catch (IOException e) {
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_ERROR");
            return DeliveryResult.failed("HTTP_ERROR");
        }
    }

    private static URI notifyUri(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        URI uri = URI.create(base);
        if (uri.getPath() != null && !uri.getPath().isEmpty()) {
            return uri;
        }
        try {
            return new URI(
                    uri.getScheme(),
                    uri.getUserInfo(),
                    uri.getHost(),
                    uri.getPort(),
                    "/",
                    uri.getQuery(),
                    uri.getFragment());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("invalid critical notify base-url", e);
        }
    }
}
