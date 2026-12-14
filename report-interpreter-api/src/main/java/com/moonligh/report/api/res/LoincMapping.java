package com.moonligh.report.api.res;

/** 规范码到 LOINC 的可选映射提示（非权威主数据）。 */
public record LoincMapping(
        /** 院内规范指标码。 */
        String canonicalCode,
        /** 对应的 LOINC 码。 */
        String loincCode,
        /** 展示名。 */
        String display) {
}
