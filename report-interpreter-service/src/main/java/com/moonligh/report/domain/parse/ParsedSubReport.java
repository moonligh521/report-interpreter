package com.moonligh.report.domain.parse;

import java.time.Instant;

/** 解析出的子报告。 */
public record ParsedSubReport(
        /** 子报告标识 */
        String subReportId,
        /** 标题 */
        String title,
        /** 报告时间 */
        Instant reportTime,
        /** 页码 */
        Integer pageIndex) {
}
