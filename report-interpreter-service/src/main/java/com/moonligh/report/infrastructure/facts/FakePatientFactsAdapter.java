package com.moonligh.report.infrastructure.facts;

import java.time.Instant;

import com.moonligh.report.domain.rule.FactsSource;
import com.moonligh.report.domain.rule.PatientFacts;
import com.moonligh.report.domain.rule.PatientFactsPort;
import com.moonligh.report.domain.rule.PatientFactsResolution;

/**
 * 测试用人口学：约定 patientId 前缀；未知 id → UNKNOWN。
 * <ul>
 *   <li>{@code demo-adult-*} → 42 岁 M</li>
 *   <li>{@code demo-child-*} → 10 岁 F</li>
 * </ul>
 */
public final class FakePatientFactsAdapter implements PatientFactsPort {

    public static final String ADULT_PREFIX = "demo-adult-";
    public static final String CHILD_PREFIX = "demo-child-";

    /** 按患者标识前缀给出固定人口学。 */
    @Override
    public PatientFactsResolution resolve(String patientId, Instant asOf) {
        // 没有患者标识
        if (patientId == null || patientId.isBlank()) {
            return PatientFactsResolution.unknown(FactsSource.FAKE, "MISSING_PATIENT_ID");
        }
        // 成人前缀
        if (patientId.startsWith(ADULT_PREFIX)) {
            return new PatientFactsResolution(new PatientFacts(42, "M", null), FactsSource.FAKE, false, null);
        }
        // 儿童前缀
        if (patientId.startsWith(CHILD_PREFIX)) {
            return new PatientFactsResolution(new PatientFacts(10, "F", null), FactsSource.FAKE, false, null);
        }
        return PatientFactsResolution.unknown(FactsSource.FAKE, "UNKNOWN_PATIENT");
    }
}
