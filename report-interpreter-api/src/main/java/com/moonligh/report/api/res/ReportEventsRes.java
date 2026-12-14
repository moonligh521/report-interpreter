package com.moonligh.report.api.res;

import java.util.List;

/**
 * GET /api/report/reports/{reportId}/events：当前 epoch 下已落库事件（按 sequence 升序）与三条生命周期。
 */
public record ReportEventsRes(
        /** 报告编号。 */
        String reportId,
        /** 当前代已落库事件，按序号升序。 */
        List<ReportSseEventRes> events,
        /** 三条互相独立的进度。 */
        ReportLifecycleRes lifecycle) {
}
