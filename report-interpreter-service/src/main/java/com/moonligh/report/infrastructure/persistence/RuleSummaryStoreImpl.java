package com.moonligh.report.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.rule.RuleSummaryStore;

/** 规则汇总的持久化实现。 */
@Component
public class RuleSummaryStoreImpl implements RuleSummaryStore {

    private final ReportRuleSummaryMapper mapper;

    public RuleSummaryStoreImpl(ReportRuleSummaryMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条规则汇总。 */
    @Override
    public void insert(ReportRuleSummaryRow row) {
        // 插入规则汇总
        mapper.insert(row);
    }

    /** 按报告和解析版本查询汇总。 */
    @Override
    public Optional<ReportRuleSummaryRow> find(String reportId, int parseVersion) {
        // 按报告和解析版本查询汇总
        return Optional.ofNullable(mapper.find(reportId, parseVersion));
    }
}