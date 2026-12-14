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
import com.moonligh.report.api.msg.ArchiveOutboxMessage;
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

    /** 把档案消息投到 HTTP 通道。 */
    @Override
    public ArchiveDeliveryResult send(ArchiveOutboxMessage message) {
        // 序列化或网络失败按错误码返回
        try {
            // 序列化消息
            byte[] payload = JSON.writeValueAsBytes(message);
            // 组装带幂等键的请求
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(notifyUri(config.getBaseUrl()))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", message.eventId())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            // 发出请求并丢掉正文
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            // 读取状态码
            int status = response.statusCode();
            // 2xx 视为接受
            if (status >= 200 && status < 300) {
                // 记下投递成功
                log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                        message.eventId(), message.reportId(), status, (String) null);
                // 返回成功
                return ArchiveDeliveryResult.ok();
            }
            // 拼出 HTTP 错误码
            String errorCode = "HTTP_" + status;
            // 记下投递失败
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), status, errorCode);
            // 返回失败
            return ArchiveDeliveryResult.failed(errorCode);
        } catch (java.net.http.HttpTimeoutException e) {
            // 记下超时
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_TIMEOUT");
            // 返回超时
            return ArchiveDeliveryResult.failed("HTTP_TIMEOUT");
        } catch (InterruptedException e) {
            // 恢复中断标记
            Thread.currentThread().interrupt();
            // 记下中断
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_ERROR");
            // 返回失败
            return ArchiveDeliveryResult.failed("HTTP_ERROR");
        } catch (IOException e) {
            // 记下 IO 失败
            log.info("archive notify eventId={} reportId={} status={} errorCode={}",
                    message.eventId(), message.reportId(), 0, "HTTP_ERROR");
            // 返回失败
            return ArchiveDeliveryResult.failed("HTTP_ERROR");
        }
    }

    /** 准备档案 JSON，时间写成文本。 */
    private static ObjectMapper archiveJson() {
        // 准备时间模块
        SimpleModule instants = new SimpleModule();
        // 注册时间序列化
        instants.addSerializer(Instant.class, new JsonSerializer<Instant>() {
            /** 把时间写成文本。 */
            @Override
            public void serialize(Instant value, JsonGenerator gen, SerializerProvider serializers)
                    throws IOException {
                // 写出 ISO 文本
                gen.writeString(value.toString());
            }
        });
        // 装上模块
        return new ObjectMapper().registerModule(instants);
    }

    /** 没有路径时补上根路径。 */
    private static URI notifyUri(String baseUrl) {
        // 去掉两端空白
        String base = baseUrl == null ? "" : baseUrl.trim();
        // 解析地址
        URI uri = URI.create(base);
        // 已有路径就原样用
        if (uri.getPath() != null && !uri.getPath().isEmpty()) {
            // 返回原地址
            return uri;
        }
        // Splice "/" only; keep raw query/fragment so a%26b is not decoded to a&b.
        StringBuilder rebuilt = new StringBuilder();
        // 有协议就拼上
        if (uri.getScheme() != null) {
            // 写入协议
            rebuilt.append(uri.getScheme()).append(':');
        }
        // 写入双斜线
        rebuilt.append("//");
        // 有主机就拼上
        if (uri.getRawAuthority() != null) {
            // 写入主机
            rebuilt.append(uri.getRawAuthority());
        }
        // 补上根路径
        rebuilt.append('/');
        // 有查询就拼上
        if (uri.getRawQuery() != null) {
            // 写入查询
            rebuilt.append('?').append(uri.getRawQuery());
        }
        // 有片段就拼上
        if (uri.getRawFragment() != null) {
            // 写入片段
            rebuilt.append('#').append(uri.getRawFragment());
        }
        // 解析补全后的地址
        return URI.create(rebuilt.toString());
    }
}
