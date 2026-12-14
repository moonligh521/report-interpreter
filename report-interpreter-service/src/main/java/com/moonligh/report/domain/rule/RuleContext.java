package com.moonligh.report.domain.rule;

import java.math.BigDecimal;
import java.time.Instant;

import com.moonligh.report.api.res.FieldConfidence;

/**
 * 规则上下文（强类型，R-R10）。快照 JSON 由本 record 序列化，读回仍反序列化为本 record。
 * age/sex/pregnancyStatus/institution/method/specimenTime 当前无数据源时为 null，
 * 规则必要条件缺失会得到 UNKNOWN，不会被猜测填充。
 */
public record RuleContext(
        /** 指标标识 */
        String indicatorId,
        /** 规范码 */
        String canonicalCode,
        /** 指标值 */
        BigDecimal value,
        /** 单位 */
        String unit,
        /** 标本 */
        String specimenType,
        /** 年龄，岁 */
        Integer age,
        /** 性别 */
        String sex,
        /** 妊娠状态 */
        String pregnancyStatus,
        /** 机构 */
        String institution,
        /** 检测方法 */
        String method,
        /** 标本时间 */
        Instant specimenTime,
        /** 字段置信度 */
        FieldConfidence fieldConfidence,
        /** 原文区间 */
        ReferenceRangeEvidence referenceRangeEvidence) {
}
