package com.moonligh.report.api.res;

import java.util.List;

/** 危急通知批量派发结果。 */
public record CriticalDispatchDueRes(
        /** 本批已派发的危急通知。 */
        List<CriticalNotificationOutboxRes> items) {
}
