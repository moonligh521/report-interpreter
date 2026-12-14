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

    /** 装配假的解读模型。 */
    @Bean
    public FakeInterpretationModel fakeInterpretationModel() {
        return new FakeInterpretationModel();
    }

    /** 按连接超时创建模型客户端。 */
    @Bean
    public HttpClient llmHttpClient(ReportProperties properties) {
        // 取模型超时
        ReportProperties.Llm llm = properties.getInterpretation().getLlm();
        // 只设连接超时
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(llm.getConnectTimeoutMs()))
                .build();
    }

    /** 装配真实模型调用。 */
    @Bean
    public HttpOpenAiInterpretationModel httpOpenAiInterpretationModel(
            HttpClient llmHttpClient, ReportProperties properties) {
        // 客户端和配置交给模型
        return new HttpOpenAiInterpretationModel(llmHttpClient, properties);
    }

    /** 按配置选择解读模型。地址为空则装配失败。 */
    @Bean
    @Primary
    @ConditionalOnMissingBean(SwitchableInterpretationModel.class)
    public InterpretationModel interpretationModel(
            ReportProperties properties,
            FakeInterpretationModel fake,
            HttpOpenAiInterpretationModel http) {
        // 读取模型适配器
        String adapter = properties.getInterpretation().getModelAdapter();
        // 真实模型
        if ("http-openai".equalsIgnoreCase(adapter)) {
            // 地址不能空
            String base = properties.getInterpretation().getLlm().getBaseUrl();
            // 地址为空就失败
            if (base == null || base.isBlank()) {
                throw new IllegalStateException(
                        "report.interpretation.llm.base-url is required for http-openai");
            }
            return http;
        }
        // 其余走假模型
        return fake;
    }
}
