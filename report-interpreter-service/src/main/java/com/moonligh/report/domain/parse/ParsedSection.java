package com.moonligh.report.domain.parse;

/** 解析出的段落。 */
public record ParsedSection(
        /** 标识 */
        String id,
        /** 标题 */
        String title) {
}
