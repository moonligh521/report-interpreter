package com.moonligh.report.api.res;

/** 印象 / 结论。 */
public record AssessmentDto(
        /** 结论编号。 */
        String id,
        /** 结论正文。 */
        String text) {
}
