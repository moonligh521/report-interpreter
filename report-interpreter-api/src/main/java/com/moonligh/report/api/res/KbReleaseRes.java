package com.moonligh.report.api.res;

/**
 * KB 发布/撤回结果。
 */
public record KbReleaseRes(
        String docId,
        String fromStatus,
        String toStatus,
        String eventId,
        boolean noop) {
}
