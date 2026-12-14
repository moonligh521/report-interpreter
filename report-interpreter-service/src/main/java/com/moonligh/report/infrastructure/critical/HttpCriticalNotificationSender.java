package com.moonligh.report.infrastructure.critical;

import java.io.IOException;
import java.net.URI;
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

    /** 把危急通知投到 HTTP 通道。 */
    @Override
    public DeliveryResult send(CriticalNotificationMessage message) {
        // 序列化或网络失败按错误码返回
        try {
            // 序列化消息
            byte[] payload = json.writeValueAsBytes(message);
            // 组装带幂等键的请求
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(notifyUri(config.getBaseUrl()))
                    .timeout(Duration.ofMillis(config.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", message.idempotencyKey())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            // 发出请求并丢掉正文
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            // 读取状态码
            int status = response.statusCode();
            // 2xx 视为接受
            if (status >= 200 && status < 300) {
                // 记下发送成功
                log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), status, (String) null);
                // 返回成功
                return DeliveryResult.ok();
            }
            // 拼出 HTTP 错误码
            String errorCode = "HTTP_" + status;
            // 记下发送失败
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), status, errorCode);
            // 返回失败
            return DeliveryResult.failed(errorCode);
        } catch (java.net.http.HttpTimeoutException e) {
            // 记下超时
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_TIMEOUT");
            // 返回超时
            return DeliveryResult.failed("HTTP_TIMEOUT");
        } catch (InterruptedException e) {
            // 恢复中断标记
            Thread.currentThread().interrupt();
            // 记下中断
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_ERROR");
            // 返回失败
            return DeliveryResult.failed("HTTP_ERROR");
        } catch (IOException e) {
            // 记下 IO 失败
            log.info("critical notify outboxId={} status={} errorCode={}", message.outboxId(), 0, "HTTP_ERROR");
            // 返回失败
            return DeliveryResult.failed("HTTP_ERROR");
        }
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
