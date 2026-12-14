package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;

/** report_question 行。responseJson 用于幂等回放强类型答复。 */
public record ReportQuestionRow(
        /** 答复标识 */
        String answerId,
        /** 报告标识 */
        String reportId,
        /** 问题 */
        String question,
        /** 关注编码 JSON */
        String focusCodesJson,
        /** 幂等键 */
        String idempotencyKey,
        /** 答复 JSON */
        String responseJson,
        /** 结果码 */
        Integer resultCode,
        /** 创建时间 */
        Instant createdAt) {
}
