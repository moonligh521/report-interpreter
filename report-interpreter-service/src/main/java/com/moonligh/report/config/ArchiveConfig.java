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

    @Bean
    public ArchiveOutboxManager archiveOutboxManager(ArchiveOutboxStore store, ReportProperties properties) {
        return new ArchiveOutboxManager(store, properties.getArchive().getMaxAttempts());
    }

    @Bean
    public ArchiveConsumer archiveConsumer(ArchiveRecordStore records) {
        return new ArchiveConsumer(records);
    }

    @Bean
    public HttpClient archiveHttpClient(ReportProperties properties) {
        ReportProperties.Archive.Http http = properties.getArchive().getHttp();
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(http.getConnectTimeoutMs()))
                .build();
    }

    @Bean
    public HttpArchiveSender httpArchiveSender(HttpClient archiveHttpClient, ReportProperties properties) {
        return new HttpArchiveSender(archiveHttpClient, properties);
    }

    @Bean
    @Primary
    public ArchiveSender archiveSender(
            ReportProperties properties,
            ArchiveConsumer consumer,
            HttpArchiveSender http) {
        String adapter = properties.getArchive().getSenderAdapter();
        if ("http".equalsIgnoreCase(adapter)) {
            if (properties.getShadow().isEnabled()) {
                throw new IllegalStateException(
                        "report.shadow.enabled forbids http sender-adapter for archive");
            }
            String base = properties.getArchive().getHttp().getBaseUrl();
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.archive.http.base-url is required for http");
            }
            return http;
        }
        if ("fake".equalsIgnoreCase(adapter)) {
            return consumer::deliver;
        }
        throw new IllegalStateException("unsupported report.archive.sender-adapter: " + adapter);
    }
}
