package com.moonligh.report.api.res;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * CRITICAL_ALERT：Java 模板产出的危急提醒块（不依赖模型）。
 */
public record CriticalAlertPayload(
        /** 解读编号。 */
        String interpretationId,
        /** 提醒块编号。 */
        String blockId,
        /** 触发危急的规范指标码。 */
        String canonicalCode,
        /** 模板生成的提醒正文。 */
        String text) implements ReportEventPayload {

    /** 返回危急提醒事件类型。 */
    @Override
    @JsonIgnore
    public ReportEventType type() {
        return ReportEventType.CRITICAL_ALERT;
    }
}
