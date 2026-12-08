package com.moonligh.report.api.res;

import java.util.List;

/**
 * 报告详情：当前 active 解析版本及其指标，外加身份、危急覆盖与规则结果。
 * blockCode 为阻断类平台错误码（4106/4108/4109/4110），无阻断时为 null；
 * archiveBlocked=true 表示默认禁止自动归档；safeNormalAllowed=false 表示不得对外表述为「安全正常」。
 * LAB_PANEL 的 subReports / sections / findings / assessments 为空列表。
 */
public record ReportDetailRes(
        /** 报告编号。 */
        String reportId,
        /** 报告类型。 */
        String reportType,
        /** 当前报告状态。 */
        String status,
        /** 当前生效的解析版本。 */
        int parseVersion,
        /** 该解析版本是否正在生效。 */
        boolean activeParse,
        /** 整份解析置信度。 */
        double parseConfidence,
        /** 当前版本的指标。 */
        List<IndicatorDto> indicators,
        /** 身份是否与期望就诊人一致。 */
        IdentityCheckRes identityCheck,
        /** 危急项是否都被覆盖到。 */
        CriticalCoverageRes criticalCoverage,
        /** 超出参考区间的命中，不等于危急。 */
        List<AbnormalHitRes> abnormals,
        /** 危急命中。 */
        List<CriticalHitRes> criticalHits,
        /** 禁止自动归档。 */
        boolean archiveBlocked,
        /** 允许对外说成正常。 */
        boolean safeNormalAllowed,
        /** 阻断错误码；没有阻断时为空。 */
        Integer blockCode,
        /** 规则集版本。 */
        String ruleVersion,
        /** 子报告；检验单为空。 */
        List<SubReportDto> subReports,
        /** 结构段落；检验单为空。 */
        List<SectionDto> sections,
        /** 所见；检验单为空。 */
        List<FindingDto> findings,
        /** 印象或结论；检验单为空。 */
        List<AssessmentDto> assessments) {
}
