package com.moonligh.report.api.msg;

import java.util.List;

import com.moonligh.report.api.res.FhirHints;
import com.moonligh.report.api.res.IndicatorDto;
import com.moonligh.report.api.res.SectionDto;

/**
 * 档案 Outbox 消息 schemaVersion=2：在 V1 字段上增加 reportType、sections、可选 fhirHints。
 * 消费方按 eventId 幂等；含完整指标，禁止写入日志。
 */
public record ArchiveOutboxMessageV2(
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
        String identityStatus,
        /** 报告类型。 */
        String reportType,
        /** 报告结构段落。 */
        List<SectionDto> sections,
        /** 可选的下游交换提示。 */
        FhirHints fhirHints) {

    public ArchiveOutboxMessageV2 {
        indicators = indicators == null ? List.of() : List.copyOf(indicators);
        sections = sections == null ? List.of() : List.copyOf(sections);
    }
}
