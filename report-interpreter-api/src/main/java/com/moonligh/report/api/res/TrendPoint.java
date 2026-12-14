package com.moonligh.report.api.res;

import java.math.BigDecimal;
import java.time.Instant;

/** 趋势序列中的单点（已规范化数值）。 */
public record TrendPoint(
        /** 来源报告编号。 */
        String reportId,
        /** 标本时间。 */
        Instant specimenTime,
        /** 规范化后的数值。 */
        BigDecimal normalizedValue,
        /** 规范化后的单位。 */
        String normalizedUnit,
        /** 该点所属解析版本。 */
        int parseVersion) {
}
