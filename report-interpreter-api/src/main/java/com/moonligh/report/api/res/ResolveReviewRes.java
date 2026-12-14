package com.moonligh.report.api.res;

/** 复核结案结果。 */
public record ResolveReviewRes(
        /** 复核任务编号。 */
        String reviewTaskId,
        /** 结案后的状态。 */
        String status) {
}
