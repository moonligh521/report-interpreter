package com.moonligh.report.domain.parse;

/**
 * 报告解析 SPI。每种报告类型至多一个实现；禁止无条件多引擎串行。
 */
public interface ReportParser {

    /** 是否接手这份解析上下文。 */
    boolean supports(ParseContext context);

    /** 解析这份报告。 */
    ParseResult parse(ParseContext context);
}