package com.moonligh.report.api.req;

/**
 * KB 撤回请求。reviewedBy / reviewNote 必填；reason 可选。
 */
public record KbRetireReq(
        /** 审核人，必填。 */
        String reviewedBy,
        /** 审核说明，必填。 */
        String reviewNote,
        /** 撤回原因，可空。 */
        String reason) {
}
