package com.moonligh.report.domain.rule;

import java.math.BigDecimal;

/**
 * 版本化分层参考区间（可含年龄/性别条件；null 表示不限制）。
 */
public record ReferenceRangeRule(
        /** 规则标识 */
        String ruleId,
        /** 规则版本 */
        String version,
        /** 规范码 */
        String canonicalCode,
        /** 标本 */
        String specimenType,
        /** 单位 */
        String unit,
        /** 参考下限 */
        BigDecimal low,
        /** 参考上限 */
        BigDecimal high,
        /** 最小年龄，含，岁 */
        Integer minAgeInclusive,
        /** 最大年龄，不含，岁 */
        Integer maxAgeExclusive,
        /** 性别 */
        String sex) {

    /** 校验规则必填，并整理性别。 */
    public ReferenceRangeRule {
        // 规则标识不能为空
        if (ruleId == null || ruleId.isBlank()) {
            // 拒绝缺少规则标识
            throw new IllegalArgumentException("ruleId is required");
        }
        // 版本不能为空
        if (version == null || version.isBlank()) {
            // 拒绝缺少版本
            throw new IllegalArgumentException("version is required");
        }
        // 规范码不能为空
        if (canonicalCode == null || canonicalCode.isBlank()) {
            // 拒绝缺少规范码
            throw new IllegalArgumentException("canonicalCode is required");
        }
        // 标本不能为空
        if (specimenType == null || specimenType.isBlank()) {
            // 拒绝缺少标本
            throw new IllegalArgumentException("specimenType is required");
        }
        // 单位不能为空
        if (unit == null || unit.isBlank()) {
            // 拒绝缺少单位
            throw new IllegalArgumentException("unit is required");
        }
        // 下限必须小于上限
        if (low == null || high == null || low.compareTo(high) >= 0) {
            // 拒绝无效区间
            throw new IllegalArgumentException("low < high required");
        }
        // 空白性别视为不限制
        sex = sex == null || sex.isBlank() ? null : sex.trim();
    }

    /** 人群条件是否匹配；缺年龄/性别且规则要求时返回 false。 */
    public boolean matchesDemographics(Integer age, String patientSex) {
        // 规则限制年龄时核对年龄
        if (minAgeInclusive != null || maxAgeExclusive != null) {
            // 缺年龄则不匹配
            if (age == null) {
                // 年龄未知
                return false;
            }
            // 小于最小年龄则不匹配
            if (minAgeInclusive != null && age < minAgeInclusive) {
                // 年龄偏小
                return false;
            }
            // 达到最大年龄则不匹配
            if (maxAgeExclusive != null && age >= maxAgeExclusive) {
                // 年龄超出
                return false;
            }
        }
        // 规则限制性别时核对性别
        if (sex != null) {
            // 缺性别则不匹配
            if (patientSex == null || patientSex.isBlank()) {
                // 性别未知
                return false;
            }
            // 性别忽略大小写后一致才匹配
            return sex.equalsIgnoreCase(patientSex.trim());
        }
        // 没有性别限制则匹配
        return true;
    }
}
