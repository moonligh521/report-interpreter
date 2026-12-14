package com.moonligh.report.domain.parse;

import java.util.ArrayList;
import java.util.List;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;

/**
 * 质量门禁：证据完整性优先，置信度为辅；页级解析失败状态汇总为文档级。
 * 任一 parseFailed 页 → 文档不得 PASSED；LOW_CONFIDENCE → NEED_MANUAL_REVIEW。
 * 注意：ReportMeta.failedPages 仍留给 CriticalCoverage，不在此当作解析硬失败。
 */
public final class ParseQualityGate {

    private ParseQualityGate() {
    }

    /** 未 PASSED 则抛 4102。 */
    public static void check(ParseResult result) {
        // 先得出质量结论
        QualityVerdict verdict = evaluate(result);
        // 未通过则抛业务异常
        if (!verdict.passed()) {
            // 取首条问题或默认文案
            String detail = verdict.issues().isEmpty()
                    ? "质量门禁未通过"
                    : verdict.issues().get(0).message();
            // 抛出解析失败
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, detail);
        }
    }

    /** 汇总文档级质量结论。 */
    public static QualityVerdict evaluate(ParseResult result) {
        // 收集质量问题
        List<QualityIssue> issues = new ArrayList<>();
        // 结果为空则判失败
        if (result == null) {
            // 记下空结果
            issues.add(new QualityIssue("EMPTY_RESULT", "解析结果为空"));
            // 返回失败结论
            return new QualityVerdict(DocumentQualityStatus.FAILED, issues);
        }
        // 是否解析出指标
        boolean hasIndicators = result.indicators() != null && !result.indicators().isEmpty();
        // 是否解析出结构
        boolean hasStructure = result.structure() != null && !result.structure().isEmpty();
        // 元信息为空时用空元信息
        ReportMeta meta = result.meta() == null ? ReportMeta.EMPTY : result.meta();

        // 有解析失败页则记问题
        if (!meta.parseFailedPages().isEmpty()) {
            // 写入失败页问题
            issues.add(new QualityIssue(
                    "PARSE_FAILED_PAGES",
                    "存在解析失败页: " + meta.parseFailedPages()));
        }
        // 有低置信页则记问题
        if (!meta.lowConfidencePages().isEmpty()) {
            // 写入低置信页问题
            issues.add(new QualityIssue(
                    "LOW_CONFIDENCE_PAGES",
                    "存在低置信页: " + meta.lowConfidencePages()));
        }

        // 有指标时核对原文证据
        if (hasIndicators) {
            // 逐个指标检查
            for (ParsedIndicator ind : result.indicators()) {
                // 取原文位置
                var ev = ind.evidence();
                // 缺页码或原文则记问题
                if (ev == null || ev.pageIndex() == null || ev.pageIndex() < 0
                        || ev.rawText() == null || ev.rawText().isBlank()) {
                    // 写入缺证据问题
                    issues.add(new QualityIssue("MISSING_EVIDENCE", "指标缺少 pageIndex/rawText 原文证据"));
                }
                // 缺原始名称或原始值则记问题
                if (ind.rawName() == null || ind.rawName().isBlank()
                        || ind.rawValue() == null || ind.rawValue().isBlank()) {
                    // 写入缺原始字段问题
                    issues.add(new QualityIssue("MISSING_RAW_FIELDS", "指标缺少原始名称或原始值"));
                }
            }
        }

        // 证据或原始字段是否已坏
        boolean evidenceBroken = issues.stream().anyMatch(i ->
                "MISSING_EVIDENCE".equals(i.code()) || "MISSING_RAW_FIELDS".equals(i.code()));
        // 是否有解析失败页
        boolean hasParseFailedPages = !meta.parseFailedPages().isEmpty();
        // 是否有低置信页
        boolean hasLowConfPages = !meta.lowConfidencePages().isEmpty();

        // 既无指标也无结构则失败
        if (!hasIndicators && !hasStructure) {
            // 写入无内容问题
            issues.add(new QualityIssue("NO_CONTENT", "未解析出任何指标或结构内容"));
            // 返回失败结论
            return new QualityVerdict(DocumentQualityStatus.FAILED, issues);
        }

        // 证据损坏或有失败页则失败
        if (evidenceBroken || hasParseFailedPages) {
            // 返回失败结论
            return new QualityVerdict(DocumentQualityStatus.FAILED, issues);
        }

        // 页级 LOW_CONFIDENCE → 文档 NEED_MANUAL_REVIEW；字段级低置信留给规则层（如适用性 UNKNOWN）。
        if (hasLowConfPages) {
            // 返回需人工复核
            return new QualityVerdict(DocumentQualityStatus.NEED_MANUAL_REVIEW, issues);
        }

        // 返回通过结论
        return new QualityVerdict(DocumentQualityStatus.PASSED, issues);
    }
}
