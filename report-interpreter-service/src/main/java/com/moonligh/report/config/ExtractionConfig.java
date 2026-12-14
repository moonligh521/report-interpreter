package com.moonligh.report.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.parse.DocumentExtractionPort;
import com.moonligh.report.infrastructure.extraction.FakeDocumentExtractionAdapter;
import com.moonligh.report.infrastructure.extraction.HttpDocumentExtractionAdapter;

/**
 * 抽取端口装配：默认 Fake；mode=http 时切换 Http 适配器。
 */
@Configuration
public class ExtractionConfig {

    /** 装配假的文档抽取。 */
    @Bean
    public FakeDocumentExtractionAdapter fakeDocumentExtractionAdapter() {
        return new FakeDocumentExtractionAdapter();
    }

    /** 按连接超时创建抽取客户端。 */
    @Bean
    public HttpClient extractionHttpClient(ReportProperties properties) {
        // 取抽取超时
        ReportProperties.Extraction e = properties.getParse().getExtraction();
        // 只设连接超时
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(e.getConnectTimeoutMs()))
                .build();
    }

    /** 装配真实文档抽取。 */
    @Bean
    public HttpDocumentExtractionAdapter httpDocumentExtractionAdapter(
            HttpClient extractionHttpClient, ReportProperties properties) {
        // 客户端和配置交给适配器
        return new HttpDocumentExtractionAdapter(extractionHttpClient, properties);
    }

    /** 按抽取模式选择端口。 */
    @Bean
    @Primary
    public DocumentExtractionPort documentExtractionPort(
            ReportProperties properties,
            FakeDocumentExtractionAdapter fake,
            HttpDocumentExtractionAdapter http) {
        // 读取抽取模式
        String mode = properties.getParse().getExtraction().getMode();
        // 真实抽取
        if ("http".equalsIgnoreCase(mode)) {
            return http;
        }
        // 其余走假抽取
        return fake;
    }
}
