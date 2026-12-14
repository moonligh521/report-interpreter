package com.moonligh.report.infrastructure.catalog;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.domain.rule.ClinicalCatalog;
import com.moonligh.report.domain.rule.ClinicalCatalogPort;
import com.moonligh.report.domain.rule.CriticalRuleTable;
import com.moonligh.report.domain.rule.ReferenceRangeRule;

/**
 * Fake 临床目录：仅内置最终版；未知版本 → 4106，禁止静默回退。
 */
public final class FakeClinicalCatalogAdapter implements ClinicalCatalogPort {

    /** 当前内置目录版本。 */
    public static final String VERSION = "builtin";

    private final Map<String, ClinicalCatalog> byVersion;

    public FakeClinicalCatalogAdapter() {
        Map<String, ClinicalCatalog> map = new LinkedHashMap<>();
        // 放入内置目录
        map.put(VERSION, catalog());
        // 冻结版本表
        this.byVersion = Map.copyOf(map);
    }

    /** 按版本加载目录，未知版本失败。 */
    @Override
    public ClinicalCatalog load(String version) {
        // 版本为空
        if (version == null || version.isBlank()) {
            throw new BusinessException(ErrorCode.REPORT_RULE_PENDING_REVIEW, "clinical catalog version is blank");
        }
        ClinicalCatalog catalog = byVersion.get(version);
        // 没有这个版本
        if (catalog == null) {
            throw new BusinessException(
                    ErrorCode.REPORT_RULE_PENDING_REVIEW, "clinical catalog version not found: " + version);
        }
        return catalog;
    }

    /** 组装内置目录。 */
    private static ClinicalCatalog catalog() {
        return new ClinicalCatalog(VERSION, CriticalRuleTable.builtIn().all(), referenceRules());
    }

    /** 组装内置参考范围。 */
    private static List<ReferenceRangeRule> referenceRules() {
        return List.of(
                new ReferenceRangeRule(
                        "REF-STD-K", VERSION, "K", "SERUM", "mmol/L",
                        new BigDecimal("3.5"), new BigDecimal("5.3"), null, null, null),
                new ReferenceRangeRule(
                        "REF-STD-NA", VERSION, "NA", "SERUM", "mmol/L",
                        new BigDecimal("135"), new BigDecimal("145"), null, null, null),
                new ReferenceRangeRule(
                        "REF-AGE-K-CHILD", VERSION, "K", "SERUM", "mmol/L",
                        new BigDecimal("3.5"), new BigDecimal("5.0"), 0, 18, null),
                new ReferenceRangeRule(
                        "REF-AGE-K-ADULT", VERSION, "K", "SERUM", "mmol/L",
                        new BigDecimal("3.5"), new BigDecimal("5.5"), 18, null, null));
    }
}
