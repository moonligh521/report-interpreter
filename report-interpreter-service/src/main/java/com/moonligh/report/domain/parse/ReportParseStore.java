package com.moonligh.report.domain.parse;

import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportIndicatorRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;
import com.moonligh.report.infrastructure.persistence.ReportSourceEvidenceRow;

/**
 * 解析结果仓储端口。
 */
public interface ReportParseStore {

    /** 查询该报告已有的最大解析版本。 */
    int maxVersion(String reportId);

    /** 把该报告此前的解析结果标为非当前。 */
    void deactivatePrevious(String reportId);

    /** 写入一条解析结果。 */
    void insertParseResult(ReportParseResultRow row);

    /** 查询当前生效的解析结果。 */
    Optional<ReportParseResultRow> findActive(String reportId);

    /** 按报告和请求键查询解析结果。 */
    Optional<ReportParseResultRow> findByRequestKey(String reportId, String requestKey);

    /** 写入指标行。 */
    void insertIndicators(List<ReportIndicatorRow> rows);

    /** 列出某次解析的指标。 */
    List<ReportIndicatorRow> listIndicators(String parseResultId);

    /** 写入指标的原文证据。 */
    void insertEvidence(ReportSourceEvidenceRow row);

    /** 按指标查询原文证据。 */
    Optional<ReportSourceEvidenceRow> findEvidence(String indicatorId);
}