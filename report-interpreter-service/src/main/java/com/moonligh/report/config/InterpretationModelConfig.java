package com.moonligh.report.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.interpret.InterpretationModel;
import com.moonligh.report.infrastructure.model.FakeInterpretationModel;
import com.moonligh.report.infrastructure.model.HttpOpenAiInterpretationModel;
import com.moonligh.report.infrastructure.model.SwitchableInterpretationModel;

/**
 * 解读模型装配：默认 Fake；可切 http-openai。
 * 集成测试若注册 {@link SwitchableInterpretationModel}，则本配置不再提供 @Primary InterpretationModel。
 */
@Configuration
public class InterpretationModelConfig {

    @Bean
    public FakeInterpretationModel fakeInterpretationModel() {
        return new FakeInterpretationModel();
    }

    @Bean
    public HttpClient llmHttpClient(ReportProperties properties) {
        ReportProperties.Llm llm = properties.getInterpretation().getLlm();
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(llm.getConnectTimeoutMs()))
                .build();
    }

    @Bean
    public HttpOpenAiInterpretationModel httpOpenAiInterpretationModel(
            HttpClient llmHttpClient, ReportProperties properties) {
        return new HttpOpenAiInterpretationModel(llmHttpClient, properties);
    }

    @Bean
    @Primary
    @ConditionalOnMissingBean(SwitchableInterpretationModel.class)
    public InterpretationModel interpretationModel(
            ReportProperties properties,
            FakeInterpretationModel fake,
            HttpOpenAiInterpretationModel http) {
        String adapter = properties.getInterpretation().getModelAdapter();
        if ("http-openai".equalsIgnoreCase(adapter)) {
            String base = properties.getInterpretation().getLlm().getBaseUrl();
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.interpretation.llm.base-url is required for http-openai");
            }
            return http;
        }
        return fake;
    }
}
