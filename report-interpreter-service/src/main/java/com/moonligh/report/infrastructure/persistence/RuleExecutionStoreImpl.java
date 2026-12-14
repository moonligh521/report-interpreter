package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.rule.RuleExecutionStore;

/** 规则执行快照的持久化实现。 */
@Component
public class RuleExecutionStoreImpl implements RuleExecutionStore {

    private final ReportRuleExecutionMapper mapper;

    public RuleExecutionStoreImpl(ReportRuleExecutionMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条规则执行快照。 */
    @Override
    public void insert(ReportRuleExecutionRow row) {
        // 插入规则执行快照
        mapper.insert(row);
    }

    /** 列出该报告的规则执行快照。 */
    @Override
    public List<ReportRuleExecutionRow> listByReport(String reportId) {
        // 按报告标识列出规则执行快照
        return mapper.listByReport(reportId);
    }
}