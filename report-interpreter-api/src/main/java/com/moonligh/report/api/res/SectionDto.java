package com.moonligh.report.api.res;

/** 报告结构段落（如超声分区）。 */
public record SectionDto(
        /** 段落编号。 */
        String id,
        /** 段落标题。 */
        String title) {
}
