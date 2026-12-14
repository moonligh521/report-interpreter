package com.moonligh.report.domain.rule;

import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportRuleSummaryRow;

/**
 * 报告级规则结论仓储端口。
 */
public interface RuleSummaryStore {

    /** 写入报告级规则结论。 */
    void insert(ReportRuleSummaryRow row);

    /** 按报告和解析版本查询规则结论。 */
    Optional<ReportRuleSummaryRow> find(String reportId, int parseVersion);
}