package com.moonligh.report.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;

/** 趋势查询行（Mapper 强类型结果）。 */
public record TrendPointRow(
        /** 报告标识 */
        String reportId,
        /** 解析版本 */
        int parseVersion,
        /** 归一化指标值 */
        BigDecimal normalizedValue,
        /** 归一化单位 */
        String normalizedUnit,
        /** 标本类型 */
        String specimenType,
        /** 采样时间 */
        Instant specimenTime) {
}
