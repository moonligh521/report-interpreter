package com.moonligh.report.api.res;

/**
 * 超参考区间命中（≠ 危急）。referenceResult 取 LOW / HIGH。
 */
public record AbnormalHitRes(
        /** 规范指标码。 */
        String canonicalCode,
        /** 相对参考区间偏低或偏高。 */
        String referenceResult,
        /** 命中的规则编号。 */
        String ruleId,
        /** 规则集版本。 */
        String ruleVersion) {
}