package com.moonligh.report.api.res;

/** 所见。sectionId 可空（如心电图无分区）。 */
public record FindingDto(
        /** 所见编号。 */
        String id,
        /** 所属段落；没有分区时可空。 */
        String sectionId,
        /** 所见正文。 */
        String text,
        /** 所在页。 */
        Integer pageIndex) {
}
