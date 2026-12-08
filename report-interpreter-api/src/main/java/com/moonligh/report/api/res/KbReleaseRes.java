package com.moonligh.report.api.res;

/**
 * KB 发布/撤回结果。
 */
public record KbReleaseRes(
        /** 知识文档编号。 */
        String docId,
        /** 变更前状态。 */
        String fromStatus,
        /** 变更后状态。 */
        String toStatus,
        /** 本次发布或撤回的事件号。 */
        String eventId,
        /** 状态未变，本次没有实际变更。 */
        boolean noop) {
}
