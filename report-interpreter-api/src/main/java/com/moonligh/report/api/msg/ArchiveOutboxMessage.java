package com.moonligh.report.api.msg;

import java.util.List;

import com.moonligh.report.api.res.IndicatorDto;

/**
 * 档案 Outbox 消息（序列化进 payload_json）。eventId 稳定（由解读 ID 派生），消费方按 eventId 幂等。
 * 仅在身份 MATCHED 且解读完成时才会生成；含完整指标，禁止写入日志。
 */
public record ArchiveOutboxMessage(
        /** 幂等事件号。 */
        String eventId,
        /** 消息结构版本。 */
        String schemaVersion,
        /** 报告编号。 */
        String reportId,
        /** 患者标识。 */
        String patientId,
        /** 解析版本。 */
        int parseVersion,
        /** 解读编号。 */
        String interpretationId,
        /** 完整指标列表。 */
        List<IndicatorDto> indicators,
        /** 身份是否与期望就诊人一致。 */
        String identityStatus) {

    public ArchiveOutboxMessage {
        indicators = indicators == null ? List.of() : List.copyOf(indicators);
    }
}
