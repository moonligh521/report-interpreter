package com.moonligh.report.domain.interpret;

/**
 * 本次解读允许引用的知识库依据（来自 HybridRecall，且仅 PUBLISHED）。
 */
public record EvidenceItem(
        /** 依据标识 */
        String evidenceId,
        /** 文档标识 */
        String docId,
        /** 标题 */
        String title,
        /** 摘录 */
        String snippet,
        /** 链接 */
        String url,
        /** 规范码 */
        String indicatorCode) {
}
