package com.moonligh.report.api.req;

/**
 * 危急通知批量派发。limit 为空时服务端按 50；会被夹到 1..200。
 */
public record CriticalDispatchDueReq(
        /** 本批最多派发条数；空则按 50，并限制在 1 到 200。 */
        Integer limit) {
}
