package com.moonligh.report.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.moonligh.report.domain.parse.ParserRegistry;
import com.moonligh.report.domain.parse.ReportParser;

/** 装配解析器注册表。 */
@Configuration
public class ParserConfig {

    /** 用全部解析器组成注册表。 */
    @Bean
    public ParserRegistry parserRegistry(List<ReportParser> parsers) {
        // 交给注册表按类型选择
        return new ParserRegistry(parsers);
    }
}