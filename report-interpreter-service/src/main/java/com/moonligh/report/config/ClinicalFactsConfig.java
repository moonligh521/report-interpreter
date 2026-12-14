package com.moonligh.report.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.rule.PatientFactsPort;
import com.moonligh.report.infrastructure.facts.FakePatientFactsAdapter;
import com.moonligh.report.infrastructure.facts.HttpIdentityPatientFactsAdapter;

/**
 * clinical-facts 人口学端口装配：默认 Fake；可切 http-identity。
 */
@Configuration
public class ClinicalFactsConfig {

    /** 装配假的人口学。 */
    @Bean
    public FakePatientFactsAdapter fakePatientFactsAdapter() {
        return new FakePatientFactsAdapter();
    }

    /** 按连接超时创建身份服务客户端。 */
    @Bean
    public HttpClient identityHttpClient(ReportProperties properties) {
        // 取身份服务超时
        ReportProperties.Identity identity = properties.getClinicalFacts().getIdentity();
        // 只设连接超时
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(identity.getConnectTimeoutMs()))
                .build();
    }

    /** 装配真实身份查询。 */
    @Bean
    public HttpIdentityPatientFactsAdapter httpIdentityPatientFactsAdapter(
            HttpClient identityHttpClient, ReportProperties properties) {
        // 客户端和配置交给适配器
        return new HttpIdentityPatientFactsAdapter(identityHttpClient, properties);
    }

    /** 按配置选择人口学来源。地址为空则装配失败。 */
    @Bean
    @Primary
    public PatientFactsPort patientFactsPort(
            ReportProperties properties,
            FakePatientFactsAdapter fake,
            HttpIdentityPatientFactsAdapter http) {
        // 读取人口学适配器
        String adapter = properties.getClinicalFacts().getPatientFactsAdapter();
        // 真实身份服务
        if ("http-identity".equalsIgnoreCase(adapter)) {
            // 地址不能空
            String base = properties.getClinicalFacts().getIdentity().getBaseUrl();
            // 地址为空就失败
            if (base == null || base.isBlank()) {
                throw new IllegalStateException("report.clinical-facts.identity.base-url is required for http-identity");
            }
            return http;
        }
        // 其余走假数据
        return fake;
    }
}
