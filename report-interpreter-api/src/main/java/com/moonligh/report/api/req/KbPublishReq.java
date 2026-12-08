package com.moonligh.report.api.req;

/**
 * KB 发布请求。reviewedBy / reviewNote 必填。
 */
public record KbPublishReq(
        /** 审核人，必填。 */
        String reviewedBy,
        /** 审核说明，必填。 */
        String reviewNote) {
}
