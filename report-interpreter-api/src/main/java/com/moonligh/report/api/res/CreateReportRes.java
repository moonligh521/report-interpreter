package com.moonligh.report.api.res;

/**
 * 创建报告任务的响应。parseVersion=0 表示尚未产生解析结果。
 */
public record CreateReportRes(
        /** 报告编号。 */
        String reportId,
        /** 任务状态。 */
        String status,
        /** 解析版本；0 表示还没有解析结果。 */
        int parseVersion) {
}