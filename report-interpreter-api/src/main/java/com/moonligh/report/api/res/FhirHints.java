package com.moonligh.report.api.res;

import java.util.List;

/**
 * 可选 FHIR 适配提示字段。本仓不实现 FHIR Server；仅供 clinical-record 等下游参考。
 */
public record FhirHints(
        /** 建议对应的资源类型。 */
        String resourceType,
        /** 规范码到 LOINC 的可选映射。 */
        List<LoincMapping> loincMappings) {

    public FhirHints {
        // 空集合改成空列表，有值则复制
        loincMappings = loincMappings == null ? List.of() : List.copyOf(loincMappings);
    }
}
