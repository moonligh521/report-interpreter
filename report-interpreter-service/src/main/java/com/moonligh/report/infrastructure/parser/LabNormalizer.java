package com.moonligh.report.infrastructure.parser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 检验指标规范化：只产出 normalized 结果，永不修改 raw。
 */
final class LabNormalizer {

    static final String NORMALIZED = "NORMALIZED";
    static final String CONVERTED = "CONVERTED";
    static final String UNIT_UNMAPPED = "UNIT_UNMAPPED";
    static final String NAME_UNMAPPED = "NAME_UNMAPPED";
    static final String VALUE_NOT_NUMERIC = "VALUE_NOT_NUMERIC";

    /** 规范化结果。 */
    record Outcome(
            /** 标准码 */
            String canonicalCode,
            /** 标本 */
            String specimenType,
            /** 指标值 */
            BigDecimal value,
            /** 标准单位 */
            String unit,
            /** 换算状态 */
            String status) {
    }

    /** 指标字典项：规范码、标本、标准单位、可换算单位到标准单位的乘数。 */
    private record Spec(
            /** 规范码 */
            String code,
            /** 标本 */
            String specimen,
            /** 标准单位 */
            String unit,
            /** 单位乘数 */
            Map<String, BigDecimal> factors) {
    }

    private static final Map<String, Spec> SPECS = Map.ofEntries(
            entry("ALT", new Spec("ALT", "SERUM", "U/L", Map.of())),
            entry("AST", new Spec("AST", "SERUM", "U/L", Map.of())),
            entry("K", new Spec("K", "SERUM", "mmol/L", Map.of("meq/l", BigDecimal.ONE))),
            entry("NA", new Spec("NA", "SERUM", "mmol/L", Map.of("meq/l", BigDecimal.ONE))),
            entry("CREA", new Spec("CREA", "SERUM", "umol/L", Map.of("mg/dl", new BigDecimal("88.4")))),
            entry("GLU", new Spec("GLU", "SERUM", "mmol/L", Map.of("mg/dl", new BigDecimal("0.0555")))));

    private static final Map<String, String> ALIASES = Map.ofEntries(
            entry("ALT", "ALT"), entry("GPT", "ALT"), entry("丙氨酸氨基转移酶", "ALT"),
            entry("AST", "AST"), entry("GOT", "AST"),
            entry("K", "K"), entry("钾", "K"), entry("NA", "NA"), entry("钠", "NA"),
            entry("CREA", "CREA"), entry("CR", "CREA"), entry("肌酐", "CREA"),
            entry("GLU", "GLU"), entry("葡萄糖", "GLU"));

    private LabNormalizer() {
    }

    /** 做一条字典项。 */
    private static <V> Map.Entry<String, V> entry(String k, V v) {
        // 键和值组成条目
        return Map.entry(k, v);
    }

    /** 把原始名称、值和单位收成规范结果。 */
    static Outcome normalize(String rawName, String rawValue, String rawUnit) {
        // 按名称查字典
        Optional<Spec> spec = lookup(rawName);
        // 名称对不上
        if (spec.isEmpty()) {
            // 返回名称未映射
            return new Outcome(null, null, null, null, NAME_UNMAPPED);
        }
        // 取出字典项
        Spec s = spec.get();
        // 解析数值
        BigDecimal value = parseNumber(rawValue);
        // 值不是数字
        if (value == null) {
            // 返回值非数字
            return new Outcome(s.code(), s.specimen(), null, null, VALUE_NOT_NUMERIC);
        }
        // 单位去空白
        String unit = rawUnit == null ? "" : rawUnit.trim();
        // 单位已是标准单位
        if (unit.equalsIgnoreCase(s.unit())) {
            // 返回已规范化
            return new Outcome(s.code(), s.specimen(), value, s.unit(), NORMALIZED);
        }
        // 查换算乘数
        BigDecimal factor = s.factors().get(unit.toLowerCase(Locale.ROOT));
        // 没有换算乘数
        if (factor == null) {
            // 返回单位未映射
            return new Outcome(s.code(), s.specimen(), null, null, UNIT_UNMAPPED);
        }
        // 按乘数换算并去掉尾零
        BigDecimal converted = value.multiply(factor).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        // 返回已换算
        return new Outcome(s.code(), s.specimen(), converted, s.unit(), CONVERTED);
    }

    /** 把文本解析成数字，空白或非法则空。 */
    static BigDecimal parseNumber(String text) {
        // 空白不当数字
        if (text == null || text.isBlank()) {
            // 返回空
            return null;
        }
        // 按十进制解析
        try {
            // 去掉空白后转数字
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            // 不是数字就空
            return null;
        }
    }

    /** 用别名查指标字典。 */
    private static Optional<Spec> lookup(String rawName) {
        // 没有名称
        if (rawName == null) {
            // 查不到
            return Optional.empty();
        }
        // 别名转成规范码
        String code = ALIASES.get(rawName.trim().toUpperCase(Locale.ROOT));
        // 用规范码取字典项
        return Optional.ofNullable(code).map(SPECS::get);
    }
}
