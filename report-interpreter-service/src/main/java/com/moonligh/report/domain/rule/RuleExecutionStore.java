package com.moonligh.report.domain.rule;

import java.util.List;

import com.moonligh.report.infrastructure.persistence.ReportRuleExecutionRow;

/**
 * 规则执行快照仓储端口。
 */
public interface RuleExecutionStore {

    /** 写入一条规则执行快照。 */
    void insert(ReportRuleExecutionRow row);

    /** 列出该报告的规则执行快照。 */
    List<ReportRuleExecutionRow> listByReport(String reportId);
}