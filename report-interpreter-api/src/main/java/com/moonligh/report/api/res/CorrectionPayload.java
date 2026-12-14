package com.moonligh.report.api.res;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * CORRECTION：新解读取代同报告早先的解读；客户端应以 interpretationId 对应的内容为准。
 * 不影响已登记的危急事件。
 */
public record CorrectionPayload(
        /** 被取代的旧解读。 */
        String supersededInterpretationId,
        /** 新解读编号。 */
        String interpretationId,
        /** 修订原因。 */
        String reason) implements ReportEventPayload {

    /** 返回修订事件类型。 */
    @Override
    @JsonIgnore
    public ReportEventType type() {
        return ReportEventType.CORRECTION;
    }
}
