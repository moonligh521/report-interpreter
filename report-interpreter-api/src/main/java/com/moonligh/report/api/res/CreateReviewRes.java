package com.moonligh.report.api.res;

/**
 * 复核任务创建结果。
 */
public record CreateReviewRes(
        /** 复核任务编号。 */
        String reviewTaskId,
        /** 任务状态。 */
        String status) {
}