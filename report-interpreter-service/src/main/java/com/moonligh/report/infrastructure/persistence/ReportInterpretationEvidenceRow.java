package com.moonligh.report.infrastructure.persistence;

/**
 * report_interpretation_evidence 行：解读块实际引用的 KB 依据快照。
 */
public record ReportInterpretationEvidenceRow(
        /** 标识 */
        String id,
        /** 解读标识 */
        String interpretationId,
        /** 证据标识 */
        String evidenceId,
        /** 文档标识 */
        String docId,
        /** 标题 */
        String title,
        /** 摘录 */
        String snippet,
        /** 链接 */
        String url) {
}
