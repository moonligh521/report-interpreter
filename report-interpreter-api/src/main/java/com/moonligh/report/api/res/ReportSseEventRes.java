package com.moonligh.report.api.res;

/**
 * 一条已落库的 SSE 事件。payload 为按 eventType 分发的强类型载荷（sealed），不是 Map。
 * eventId 同时用作 SSE 的 id: 字段，客户端重连用 Last-Event-ID 续传；timestamp 为 ISO-8601 UTC 文本。
 */
public record ReportSseEventRes(
        /** 事件号，同时用于断线续传。 */
        String eventId,
        /** 报告编号。 */
        String reportId,
        /** 当前代内的递增序号。 */
        long sequence,
        /** 事件种类。 */
        ReportEventType eventType,
        /** 发生时刻，世界时文本。 */
        String timestamp,
        /** 强类型内容。 */
        ReportEventPayload payload) {
}
