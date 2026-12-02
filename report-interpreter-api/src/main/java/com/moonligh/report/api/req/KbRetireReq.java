package com.moonligh.report.api.req;

/**
 * KB 撤回请求。reviewedBy / reviewNote 必填；reason 可选。
 */
public record KbRetireReq(String reviewedBy, String reviewNote, String reason) {
}
