package com.moonligh.report.api.req;

/**
 * 危急通知批量派发。limit 为空时服务端按 50；会被夹到 1..200。
 */
public record CriticalDispatchDueReq(Integer limit) {
}
