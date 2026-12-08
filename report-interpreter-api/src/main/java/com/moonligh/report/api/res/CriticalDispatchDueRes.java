package com.moonligh.report.api.res;

import java.util.List;

/** 危急通知批量派发结果。 */
public record CriticalDispatchDueRes(List<CriticalNotificationOutboxRes> items) {
}
