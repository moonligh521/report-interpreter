package com.moonligh.report.infrastructure.archive;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.archive.ArchiveDeliveryResult;
import com.moonligh.report.domain.archive.ArchiveSender;

/**
 * HTTP 档案通道：POST base-url，按 eventId 幂等。日志仅 eventId / reportId / status / errorCode。
 */
public final class HttpArchiveSender implements ArchiveSender {

    private static final Logger log = LoggerFactory.getLogger(HttpArchiveSender.class);

    private static final ObjectMapper JSON = archiveJson();

    private final HttpClient httpClient;
    private final ReportProperties.Archive.Http config;

    public HttpArchiveSender(HttpClient archiveHttpClient, ReportProperties properties) {
        this.httpClient = archiveHttpClient;
        this.config = properties.getArchive().getHttp();
    }

    @Override
    public ArchiveDeliveryResult send(ArchiveOutboxMessageV2 message) {
        try {
            byte[] payload = JSON.writeValueAsBytes(message);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(notifyUri(config.getBaseUrl()))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", message.eventId())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                        message.eventId(), message.reportId(), status, (String) null);
                return ArchiveDeliveryResult.ok();
            }
            String errorCode = "HTTP_" + status;
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), status, errorCode);
            return ArchiveDeliveryResult.failed(errorCode);
        } catch (java.net.http.HttpTimeoutException e) {
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_TIMEOUT");
            return ArchiveDeliveryResult.failed("HTTP_TIMEOUT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_ERROR");
            return ArchiveDeliveryResult.failed("HTTP_ERROR");
        } catch (IOException e) {
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_ERROR");
            return ArchiveDeliveryResult.failed("HTTP_ERROR");
        }
    }

    private static ObjectMapper archiveJson() {
        SimpleModule instants = new SimpleModule();
        instants.addSerializer(Instant.class, new JsonSerializer<Instant>() {
            @Override
            public void serialize(Instant value, JsonGenerator gen, SerializerProvider serializers)
                    throws IOException {
                gen.writeString(value.toString());
            }
        });
        return new ObjectMapper().registerModule(instants);
    }

    private static URI notifyUri(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        URI uri = URI.create(base);
        if (uri.getPath() != null && !uri.getPath().isEmpty()) {
            return uri;
        }
        // Splice "/" only; keep raw query/fragment so a%26b is not decoded to a&b.
        StringBuilder rebuilt = new StringBuilder();
        if (uri.getScheme() != null) {
            rebuilt.append(uri.getScheme()).append(':');
        }
        rebuilt.append("//");
        if (uri.getRawAuthority() != null) {
            rebuilt.append(uri.getRawAuthority());
        }
        rebuilt.append('/');
        if (uri.getRawQuery() != null) {
            rebuilt.append('?').append(uri.getRawQuery());
        }
        if (uri.getRawFragment() != null) {
            rebuilt.append('#').append(uri.getRawFragment());
        }
        return URI.create(rebuilt.toString());
    }
}
