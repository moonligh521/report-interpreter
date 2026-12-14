package com.moonligh.report.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.FakeCriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.HttpCriticalNotificationSender;

/**
 * 危急通知通道装配：仅显式 fake（默认）或 http。http 且 base-url 空白时装配失败；未知 adapter 禁止 silent Fake 回落。
 */
@Configuration
public class CriticalNotificationConfig {

    /** 装配假的危急通知发送。 */
    @Bean
    public FakeCriticalNotificationSender fakeCriticalNotificationSender() {
        return new FakeCriticalNotificationSender();
    }

    /** 按连接超时创建危急通知客户端。 */
    @Bean
    public HttpClient criticalNotifyHttpClient(ReportProperties properties) {
        // 取危急下游超时
        ReportProperties.Critical.Http http = properties.getCritical().getHttp();
        // 只设连接超时
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(http.getConnectTimeoutMs()))
                .build();
    }

    /** 装配真实危急通知发送。 */
    @Bean
    public HttpCriticalNotificationSender httpCriticalNotificationSender(
            HttpClient criticalNotifyHttpClient, ReportProperties properties) {
        // 客户端和配置交给发送器
        return new HttpCriticalNotificationSender(criticalNotifyHttpClient, properties);
    }

    /** 按配置选择危急通知发送。影子模式禁止真实发送。 */
    @Bean
    @Primary
    public CriticalNotificationSender criticalNotificationSender(
            ReportProperties properties,
            FakeCriticalNotificationSender fake,
            HttpCriticalNotificationSender http) {
        // 读取发送适配器
        String adapter = properties.getCritical().getSenderAdapter();
        // 真实发送
        if ("http".equalsIgnoreCase(adapter)) {
            // 影子模式不允许打到真实下游
            if (properties.getShadow().isEnabled()) {
                throw new IllegalStateException(
                        "report.shadow.enabled forbids http sender-adapter for critical");
            }
            // 地址不能空
            String base = properties.getCritical().getHttp().getBaseUrl();
            // 地址为空就失败
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.critical.http.base-url is required for http");
            }
            return http;
        }
        // 显式假发送
        if ("fake".equalsIgnoreCase(adapter)) {
            return fake;
        }
        // 未知适配器直接失败
        throw new IllegalStateException(
                "unsupported report.critical.sender-adapter: " + adapter);
    }
}
