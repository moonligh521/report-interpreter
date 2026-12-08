package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.rule.ApplicabilityResult;
import com.moonligh.report.domain.rule.ApplicabilityStatus;
import com.moonligh.report.domain.rule.ClinicalCatalog;
import com.moonligh.report.domain.rule.CriticalLevel;
import com.moonligh.report.domain.rule.CriticalRule;
import com.moonligh.report.domain.rule.CriticalStatus;
import com.moonligh.report.domain.rule.CriticalValueEngine;
import com.moonligh.report.domain.rule.CriticalValueResult;
import com.moonligh.report.domain.rule.PatientFacts;
import com.moonligh.report.domain.rule.RuleCondition;
import com.moonligh.report.domain.rule.RuleContext;
import com.moonligh.report.domain.rule.RuleContextResolver;
import com.moonligh.report.domain.rule.SafetyGate;
import com.moonligh.report.infrastructure.catalog.FakeClinicalCatalogAdapter;

/** 缺人口学时 AGE 门控不得假 NOT_CRITICAL；缺目录版本 → 4106。 */
class ClinicalFactsUnknownSafetyTest {

    @Test
    void missingAgeWithAgeGatedCatalogYieldsUnknownNotNotCritical() {
        ClinicalCatalog catalog = ageGatedCatalog();
        CriticalValueEngine engine = new CriticalValueEngine(catalog.criticalRuleTable());
        SafetyGate gate = new SafetyGate();
        RuleContext ctx = new RuleContextResolver().resolve(
                "i1",
                k("4.2"),
                PatientFacts.UNKNOWN);

        ApplicabilityResult applicability = gate.applicability(ctx, catalog.criticalRuleTable().rulesFor("K"));
        assertEquals(ApplicabilityStatus.UNKNOWN, applicability.status());

        CriticalValueResult critical = engine.evaluate(ctx, applicability);
        assertEquals(CriticalStatus.UNKNOWN, critical.status());
        assertNotEquals(CriticalStatus.NOT_CRITICAL, critical.status());
    }

    @Test
    void unknownCatalogVersionMapsTo4106() {
        FakeClinicalCatalogAdapter adapter = new FakeClinicalCatalogAdapter();
        BusinessException ex = assertThrows(BusinessException.class, () -> adapter.load("missing-v9"));
        assertEquals(ErrorCode.REPORT_RULE_PENDING_REVIEW.getCode(), ex.getCode());
    }

    private static ClinicalCatalog ageGatedCatalog() {
        Set<RuleCondition> required = EnumSet.of(
                RuleCondition.CANONICAL, RuleCondition.VALUE, RuleCondition.UNIT,
                RuleCondition.SPECIMEN_TYPE, RuleCondition.FIELD_CONFIDENCE, RuleCondition.AGE);
        List<CriticalRule> critical = List.of(
                new CriticalRule("CRIT-K-HIGH", "fixture", "K", "SERUM", "mmol/L", CriticalLevel.HIGH,
                        new BigDecimal("6.0"), true, required),
                new CriticalRule("CRIT-K-LOW", "fixture", "K", "SERUM", "mmol/L", CriticalLevel.LOW,
                        new BigDecimal("2.5"), false, required));
        return new ClinicalCatalog("fixture", critical, List.of());
    }

    private static ParsedIndicator k(String value) {
        return new ParsedIndicator(
                "钾",
                value,
                "mmol/L",
                "K",
                "SERUM",
                new BigDecimal(value),
                "mmol/L",
                "OK",
                new BigDecimal("3.5"),
                new BigDecimal("5.5"),
                new FieldConfidence(0.99, 0.99, 0.99, 0.99, 0.99, 0.99, 0.99, 0.99),
                null);
    }
}
