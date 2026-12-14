package com.moonligh.report.infrastructure.archive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.moonligh.report.api.res.FhirHints;
import com.moonligh.report.api.res.IndicatorDto;
import com.moonligh.report.api.res.LoincMapping;

/**
 * 可选 FHIR 提示：按已知规范码给出 LOINC 对照；非权威、可空。
 * 内部字典用强类型条目，不把 Map 暴露为 API/领域契约。
 */
public final class FhirHintFactory {

    /** LOINC 对照项。 */
    private record Entry(
            /** LOINC 码 */
            String loinc,
            /** 显示名 */
            String display) {
    }

    private static final Map<String, Entry> LOINC = Map.of(
            "ALT", new Entry("1742-6", "Alanine aminotransferase [Enzymatic activity/volume] in Serum or Plasma"),
            "AST", new Entry("1920-8", "Aspartate aminotransferase [Enzymatic activity/volume] in Serum or Plasma"),
            "K", new Entry("2823-3", "Potassium [Moles/volume] in Serum or Plasma"),
            "NA", new Entry("2951-2", "Sodium [Moles/volume] in Serum or Plasma"),
            "CREA", new Entry("2160-0", "Creatinine [Mass/volume] in Serum or Plasma"),
            "GLU", new Entry("2345-7", "Glucose [Mass/volume] in Serum or Plasma"));

    private FhirHintFactory() {
    }

    /** 按指标规范码收集 LOINC 提示。 */
    public static FhirHints forIndicators(List<IndicatorDto> indicators) {
        // 没有指标就不给提示
        if (indicators == null || indicators.isEmpty()) {
            return null;
        }
        // 按规范码去重
        Map<String, LoincMapping> unique = new LinkedHashMap<>();
        // 逐条指标查找
        for (IndicatorDto ind : indicators) {
            // 没有规范码就跳过
            if (ind.canonicalCode() == null || ind.canonicalCode().isBlank()) {
                continue;
            }
            // 规范码转成大写
            String code = ind.canonicalCode().trim().toUpperCase(Locale.ROOT);
            // 查内置对照
            Entry e = LOINC.get(code);
            // 命中才收下
            if (e != null) {
                // 同一码只留第一次
                unique.putIfAbsent(code, new LoincMapping(code, e.loinc(), e.display()));
            }
        }
        // 没有对照就不给提示
        if (unique.isEmpty()) {
            return null;
        }
        // 组装观察类提示
        return new FhirHints("Observation", new ArrayList<>(unique.values()));
    }
}
