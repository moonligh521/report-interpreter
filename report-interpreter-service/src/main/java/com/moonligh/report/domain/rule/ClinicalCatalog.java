package com.moonligh.report.domain.rule;

import java.util.List;

/**
 * 版本化临床目录：危急规则 + 分层参考区间。禁 Map。
 */
public record ClinicalCatalog(
        /** 目录版本 */
        String version,
        /** 危急规则 */
        List<CriticalRule> criticalRules,
        /** 参考区间规则 */
        List<ReferenceRangeRule> referenceRules) {

    /** 校验版本必填，规则列表缺省为空。 */
    public ClinicalCatalog {
        // 版本不能为空
        if (version == null || version.isBlank()) {
            // 拒绝缺少版本
            throw new IllegalArgumentException("version is required");
        }
        // 危急规则为空时用空列表
        criticalRules = criticalRules == null ? List.of() : List.copyOf(criticalRules);
        // 参考区间为空时用空列表
        referenceRules = referenceRules == null ? List.of() : List.copyOf(referenceRules);
    }

    /** 用目录里的危急规则建表。 */
    public CriticalRuleTable criticalRuleTable() {
        // 返回危急规则表
        return new CriticalRuleTable(criticalRules);
    }
}
