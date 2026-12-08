package com.moonligh.report.api.req;

/**
 * KB 发布请求。reviewedBy / reviewNote 必填。
 */
public record KbPublishReq(String reviewedBy, String reviewNote) {
}
