package com.moonligh.report.domain.critical;

import java.time.Instant;

/**
 * 一次危急检出（强类型入参）。valueText 为规范化数值的字符串形式，仅用于构造「同一危急事实」幂等键。
 */
public record CriticalDetection(
        /** 报告标识。 */
        String reportId,
        /** 解析版本。 */
        int parseVersion,
        /** 指标规范码。 */
        String canonicalCode,
        /** 危急方向或级别。 */
        String criticalLevel,
        /** 规范化数值文本，只用于幂等键。 */
        String valueText,
        /** 检出时间。 */
        Instant detectionTime) {
}
