package com.moonligh.report.api.res;

import com.moonligh.report.api.msg.ArchiveOutboxMessageV2;

/** 内部查询档案 Outbox 详情（含强类型 payload）。 */
public record ArchiveOutboxRes(
        /** 投递队列行号。 */
        String outboxId,
        /** 报告编号。 */
        String reportId,
        /** 幂等事件号。 */
        String eventId,
        /** 消息结构版本。 */
        String schemaVersion,
        /** 当前投递状态。 */
        String status,
        /** 已尝试投递次数。 */
        int attemptCount,
        /** 最近一次失败原因码。 */
        String lastErrorCode,
        /** 强类型消息体。 */
        ArchiveOutboxMessageV2 payload) {
}
