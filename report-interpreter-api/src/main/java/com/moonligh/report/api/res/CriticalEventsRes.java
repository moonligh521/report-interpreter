package com.moonligh.report.api.res;

import java.util.List;

/**
 * 报告的危急事件列表（独立于解读生命周期）。
 */
public record CriticalEventsRes(
        /** 报告编号。 */
        String reportId,
        /** 已登记的危急事件。 */
        List<CriticalHitRes> events) {
}