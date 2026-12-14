package com.moonligh.report.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.moonligh.report.domain.interpret.InterpretationOutputGuard;
import com.moonligh.report.domain.interpret.InterpretationValidator;
import com.moonligh.report.domain.kb.HybridRecall;
import com.moonligh.report.domain.kb.KbChunkStore;

/** 装配时钟、召回和解读校验。 */
@Configuration
public class InterpretationConfig {

    /** 使用 UTC 时钟。 */
    @Bean
    public Clock reportClock() {
        // 用系统 UTC
        return Clock.systemUTC();
    }

    /** 装配知识召回。 */
    @Bean
    public HybridRecall hybridRecall(KbChunkStore store, Clock reportClock) {
        // 分片存储和时钟交给召回
        return new HybridRecall(store, reportClock);
    }

    /** 装配解读校验。 */
    @Bean
    public InterpretationValidator interpretationValidator() {
        return new InterpretationValidator();
    }

    /** 装配解读输出守卫。 */
    @Bean
    public InterpretationOutputGuard interpretationOutputGuard(InterpretationValidator validator) {
        // 守卫复用同一套校验
        return new InterpretationOutputGuard(validator);
    }
}
