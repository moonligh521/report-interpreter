package com.moonligh.report.api.req;

/**
 * 档案 Outbox 批量派发。limit 为空时服务端按 50；会被夹到 1..200。
 */
public record ArchiveDispatchDueReq(Integer limit) {
}
