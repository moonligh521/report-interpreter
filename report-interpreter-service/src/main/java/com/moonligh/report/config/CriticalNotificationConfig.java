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

    @Bean
    public FakeCriticalNotificationSender fakeCriticalNotificationSender() {
        return new FakeCriticalNotificationSender();
    }

    @Bean
    public HttpClient criticalNotifyHttpClient(ReportProperties properties) {
        ReportProperties.Critical.Http http = properties.getCritical().getHttp();
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(http.getConnectTimeoutMs()))
                .build();
    }

    @Bean
    public HttpCriticalNotificationSender httpCriticalNotificationSender(
            HttpClient criticalNotifyHttpClient, ReportProperties properties) {
        return new HttpCriticalNotificationSender(criticalNotifyHttpClient, properties);
    }

    @Bean
    @Primary
    public CriticalNotificationSender criticalNotificationSender(
            ReportProperties properties,
            FakeCriticalNotificationSender fake,
            HttpCriticalNotificationSender http) {
        String adapter = properties.getCritical().getSenderAdapter();
        if ("http".equalsIgnoreCase(adapter)) {
            if (properties.getShadow().isEnabled()) {
                throw new IllegalStateException(
                        "report.shadow.enabled forbids http sender-adapter for critical");
            }
            String base = properties.getCritical().getHttp().getBaseUrl();
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.critical.http.base-url is required for http");
            }
            return http;
        }
        if ("fake".equalsIgnoreCase(adapter)) {
            return fake;
        }
        throw new IllegalStateException(
                "unsupported report.critical.sender-adapter: " + adapter);
    }
}
