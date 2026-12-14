package com.moonligh.report.api.req;

/**
 * 创建人工复核任务。priority 取 NORMAL / HIGH / URGENT。
 */
public record CreateReviewReq(
        /** 报告编号。 */
        String reportId,
        /** 送复核的原因。 */
        String reason,
        /** 紧急程度：普通、高或紧急。 */
        String priority) {
}