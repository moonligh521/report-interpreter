package com.moonligh.report.domain.rule;

/**
 * 危急值结果（≠ ReferenceRangeResult ≠ 解读）。level 仅在 CRITICAL 时非空。
 */
public record CriticalValueResult(
        /** 危急状态 */
        CriticalStatus status,
        /** 危急方向 */
        CriticalLevel level,
        /** 规则标识 */
        String ruleId,
        /** 规则版本 */
        String ruleVersion) {

    /** 持久化与对外展示用：CRITICAL_HIGH / CRITICAL_LOW / NOT_CRITICAL / UNKNOWN / NO_RULE。 */
    public String code() {
        // 危急时带上方向，否则用状态名
        return status == CriticalStatus.CRITICAL ? "CRITICAL_" + level.name() : status.name();
    }
}
