package com.moonligh.report.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.parse.ReportParseStore;

/** 解析结果、指标和原文证据的持久化实现。 */
@Component
public class ReportParseStoreImpl implements ReportParseStore {

    private final ReportParseResultMapper results;
    private final ReportIndicatorMapper indicators;
    private final ReportSourceEvidenceMapper evidences;

    public ReportParseStoreImpl(
            ReportParseResultMapper results,
            ReportIndicatorMapper indicators,
            ReportSourceEvidenceMapper evidences) {
        this.results = results;
        this.indicators = indicators;
        this.evidences = evidences;
    }

    /** 查询该报告的最大解析版本。 */
    @Override
    public int maxVersion(String reportId) {
        // 查询该报告的最大解析版本
        return results.maxVersion(reportId);
    }

    /** 把该报告先前的解析结果标为非当前。 */
    @Override
    public void deactivatePrevious(String reportId) {
        // 取消先前解析结果的当前标记
        // 按报告标识更新生效状态
        results.deactivatePrevious(reportId);
    }

    /** 写入一条解析结果。 */
    @Override
    public void insertParseResult(ReportParseResultRow row) {
        // 插入解析结果
        results.insert(row);
    }

    /** 查询该报告当前生效的解析结果。 */
    @Override
    public Optional<ReportParseResultRow> findActive(String reportId) {
        // 查询当前生效的解析结果
        return Optional.ofNullable(results.findActive(reportId));
    }

    /** 按报告和请求键查询解析结果。 */
    @Override
    public Optional<ReportParseResultRow> findByRequestKey(String reportId, String requestKey) {
        // 按报告和请求键查询解析结果
        return Optional.ofNullable(results.findByRequestKey(reportId, requestKey));
    }

    /** 批量写入指标。 */
    @Override
    public void insertIndicators(List<ReportIndicatorRow> rows) {
        // 有指标才批量写入
        if (!rows.isEmpty()) {
            // 批量插入指标行
            indicators.batchInsert(rows);
        }
    }

    /** 按解析结果列出指标。 */
    @Override
    public List<ReportIndicatorRow> listIndicators(String parseResultId) {
        // 按解析结果列出指标
        return indicators.listByParseResult(parseResultId);
    }

    /** 写入一条原文证据。 */
    @Override
    public void insertEvidence(ReportSourceEvidenceRow row) {
        // 插入原文证据
        evidences.insert(row);
    }

    /** 按指标标识查询原文证据。 */
    @Override
    public Optional<ReportSourceEvidenceRow> findEvidence(String indicatorId) {
        // 按指标标识查询原文证据
        return Optional.ofNullable(evidences.findByIndicator(indicatorId));
    }
}