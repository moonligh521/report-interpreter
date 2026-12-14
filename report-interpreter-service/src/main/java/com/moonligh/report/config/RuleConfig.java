package com.moonligh.report.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.rule.ClinicalCatalog;
import com.moonligh.report.domain.rule.ClinicalCatalogPort;
import com.moonligh.report.domain.rule.CriticalCoverageChecker;
import com.moonligh.report.domain.rule.CriticalValueEngine;
import com.moonligh.report.domain.rule.ReferenceRangeEngine;
import com.moonligh.report.domain.rule.ReportIdentityConsistencyChecker;
import com.moonligh.report.domain.rule.RuleContextResolver;
import com.moonligh.report.domain.rule.SafetyGate;
import com.moonligh.report.infrastructure.catalog.FakeClinicalCatalogAdapter;

/**
 * 规则域对象装配：domain 类保持无 Spring 注解，由此处注册为 Bean。
 */
@Configuration
public class RuleConfig {

    /** 装配身份一致性检查。 */
    @Bean
    public ReportIdentityConsistencyChecker reportIdentityConsistencyChecker() {
        return new ReportIdentityConsistencyChecker();
    }

    /** 装配危急覆盖检查。 */
    @Bean
    public CriticalCoverageChecker criticalCoverageChecker() {
        return new CriticalCoverageChecker();
    }

    /** 装配规则上下文。 */
    @Bean
    public RuleContextResolver ruleContextResolver() {
        return new RuleContextResolver();
    }

    /** 装配假的临床目录。 */
    @Bean
    public FakeClinicalCatalogAdapter fakeClinicalCatalogAdapter() {
        return new FakeClinicalCatalogAdapter();
    }

    /** 按配置选择临床目录端口。目前只允许假目录。 */
    @Bean
    @Primary
    public ClinicalCatalogPort clinicalCatalogPort(
            ReportProperties properties, FakeClinicalCatalogAdapter fake) {
        // 读取目录适配器
        String adapter = properties.getClinicalFacts().getCatalog().getAdapter();
        // 不是假目录就失败
        if (!"fake".equalsIgnoreCase(adapter)) {
            throw new IllegalStateException("clinical catalog adapter not supported yet: " + adapter);
        }
        return fake;
    }

    /** 装载当前生效的临床目录。 */
    @Bean
    public ClinicalCatalog activeClinicalCatalog(ClinicalCatalogPort port, ReportProperties properties) {
        // 按配置版本装载
        return port.load(properties.getClinicalFacts().getCatalog().getActiveVersion());
    }

    /** 用目录规则装配参考范围引擎。 */
    @Bean
    public ReferenceRangeEngine referenceRangeEngine(ClinicalCatalog catalog) {
        // 带上参考范围规则
        return new ReferenceRangeEngine(catalog.referenceRules());
    }

    /** 用目录规则装配危急值引擎。 */
    @Bean
    public CriticalValueEngine criticalValueEngine(ClinicalCatalog catalog) {
        // 带上危急规则表
        return new CriticalValueEngine(catalog.criticalRuleTable());
    }

    /** 装配安全门禁。 */
    @Bean
    public SafetyGate safetyGate() {
        return new SafetyGate();
    }

    /** 装配危急通知，带上次数和升级策略版本。 */
    @Bean
    public CriticalNotificationManager criticalNotificationManager(
            CriticalEventStore store, ReportProperties properties) {
        // 带上最大次数和升级策略版本
        return new CriticalNotificationManager(
                store,
                properties.getCritical().getMaxNotifyAttempts(),
                properties.getCritical().getEscalationPolicyVersion());
    }
}
