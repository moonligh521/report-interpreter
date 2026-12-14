package com.moonligh.report.domain.parse;

/** 解析出的所见。 */
public record ParsedFinding(
        /** 标识 */
        String id,
        /** 段落标识 */
        String sectionId,
        /** 所见文本 */
        String text,
        /** 页码 */
        Integer pageIndex) {
}
