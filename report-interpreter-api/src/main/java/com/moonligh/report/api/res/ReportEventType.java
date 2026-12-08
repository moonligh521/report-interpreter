package com.moonligh.report.api.res;

/**
 * 重要 SSE 事件类型；每种类型对应一个强类型 {@link ReportEventPayload}。
 */
public enum ReportEventType {
    /** 解读开始前先落的结构化事实。 */
    STRUCTURED_RESULT,
    /** 危急提醒。 */
    CRITICAL_ALERT,
    /** 通过校验的一段解读。 */
    INTERPRETATION_DELTA,
    /** 新解读取代旧解读。 */
    CORRECTION,
    /** 流程结束时的进度快照。 */
    DONE,
    /** 终止性错误。 */
    ERROR
}
