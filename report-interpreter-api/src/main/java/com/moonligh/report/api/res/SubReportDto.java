package com.moonligh.report.api.res;

import java.time.Instant;

/** 体检册子报告。 */
public record SubReportDto(
        /** 子报告编号。 */
        String subReportId,
        /** 子报告标题。 */
        String title,
        /** 子报告时间。 */
        Instant reportTime,
        /** 起始页。 */
        Integer pageIndex) {
}
