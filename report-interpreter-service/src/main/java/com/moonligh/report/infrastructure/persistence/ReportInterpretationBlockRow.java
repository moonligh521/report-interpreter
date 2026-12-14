package com.moonligh.report.infrastructure.persistence;

/**
 * report_interpretation_block 行：仅保存通过 Guard 的块。evidenceIds 以英文逗号分隔。
 */
public record ReportInterpretationBlockRow(
        /** 标识 */
        String id,
        /** 解读标识 */
        String interpretationId,
        /** 序号 */
        int seq,
        /** 段落标识 */
        String blockId,
        /** 结论类型 */
        String claimType,
        /** 正文 */
        String content,
        /** 证据标识 */
        String evidenceIds,
        /** 校验状态 */
        String validationStatus) {
}
