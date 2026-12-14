package com.moonligh.report.domain.parse;

/** 解析出的印象/结论。 */
public record ParsedAssessment(
        /** 标识 */
        String id,
        /** 结论文本 */
        String text) {
}
