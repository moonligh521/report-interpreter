package com.moonligh.report.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.archive.ArchiveConsumer;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.domain.archive.ArchiveOutboxStore;
import com.moonligh.report.domain.archive.ArchiveRecordStore;
import com.moonligh.report.domain.archive.ArchiveSender;
import com.moonligh.report.infrastructure.archive.HttpArchiveSender;

/**
 * 档案 Outbox 域对象与通道装配：仅显式 fake（默认，直连 ArchiveConsumer.deliver）或 http。
 * http 且 base-url 空白时装配失败；未知 adapter 禁止 silent Fake 回落。
 */
@Configuration
public class ArchiveConfig {

    /** 装配档案 Outbox，带上最大尝试次数。 */
    @Bean
    public ArchiveOutboxManager archiveOutboxManager(ArchiveOutboxStore store, ReportProperties properties) {
        // 用配置里的最大尝试次数
        return new ArchiveOutboxManager(store, properties.getArchive().getMaxAttempts());
    }

    /** 装配档案消费。 */
    @Bean
    public ArchiveConsumer archiveConsumer(ArchiveRecordStore records) {
        // 用档案记录存储
        return new ArchiveConsumer(records);
    }

    /** 按连接超时创建档案 HTTP 客户端。 */
    @Bean
    public HttpClient archiveHttpClient(ReportProperties properties) {
        // 取档案下游超时
        ReportProperties.Archive.Http http = properties.getArchive().getHttp();
        // 只设连接超时
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(http.getConnectTimeoutMs()))
                .build();
    }

    /** 装配真实档案发送。 */
    @Bean
    public HttpArchiveSender httpArchiveSender(HttpClient archiveHttpClient, ReportProperties properties) {
        // 客户端和配置交给发送器
        return new HttpArchiveSender(archiveHttpClient, properties);
    }

    /** 按配置选择档案发送。影子模式禁止真实发送。 */
    @Bean
    @Primary
    public ArchiveSender archiveSender(
            ReportProperties properties,
            ArchiveConsumer consumer,
            HttpArchiveSender http) {
        // 读取发送适配器
        String adapter = properties.getArchive().getSenderAdapter();
        // 真实发送
        if ("http".equalsIgnoreCase(adapter)) {
            // 影子模式不允许打到真实下游
            if (properties.getShadow().isEnabled()) {
                throw new IllegalStateException(
                        "report.shadow.enabled forbids http sender-adapter for archive");
            }
            // 地址不能空
            String base = properties.getArchive().getHttp().getBaseUrl();
            // 地址为空就失败
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.archive.http.base-url is required for http");
            }
            return http;
        }
        // 显式假发送
        if ("fake".equalsIgnoreCase(adapter)) {
            return consumer::deliver;
        }
        // 未知适配器直接失败
        throw new IllegalStateException("unsupported report.archive.sender-adapter: " + adapter);
    }
}
