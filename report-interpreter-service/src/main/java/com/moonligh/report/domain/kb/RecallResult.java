package com.moonligh.report.domain.kb;

import java.util.List;

/**
 * 召回结果：结果为空时 emptyReason 必非 NONE。
 */
public record RecallResult(
        /** 命中的分片。 */
        List<KnowledgeChunk> chunks,
        /** 为空时的原因。 */
        RecallEmptyReason emptyReason,
        /** 命中条数。 */
        int recalledCount,
        /** 过滤表达式。 */
        String filterExpr) {

    /** 构造空召回结果。 */
    public static RecallResult empty(RecallEmptyReason reason, String filterExpr) {
        return new RecallResult(List.of(), reason, 0, filterExpr);
    }
}
