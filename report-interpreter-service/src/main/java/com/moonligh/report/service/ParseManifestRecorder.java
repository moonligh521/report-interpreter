package com.moonligh.report.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.report.domain.parse.DocumentQualityStatus;
import com.moonligh.report.domain.parse.ParseManifestStore;
import com.moonligh.report.domain.parse.ProbeDecision;
import com.moonligh.report.domain.parse.QualityIssue;
import com.moonligh.report.infrastructure.persistence.ReportParseManifestRow;
import com.moonligh.consult.framework.Ids;

/**
 * Manifest 写入；失败路径用新事务，避免随 4102 回滚丢失审计摘要。
 */
@Service
public class ParseManifestRecorder {

    private final ParseManifestStore store;
    private final ObjectMapper json = new ObjectMapper();

    public ParseManifestRecorder(ParseManifestStore store) {
        this.store = store;
    }

    /** 写入解析清单。 */
    public void record(ReportParseManifestRow row) {
        // 插入清单行
        store.insert(row);
    }

    /** 用新事务写入失败清单。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailureNewTx(ReportParseManifestRow row) {
        // 失败也单独落库
        store.insert(row);
    }

    /** 组装一条解析清单。 */
    public ReportParseManifestRow row(
            String reportId,
            String documentHash,
            int parseVersion,
            String parserType,
            String parserVersion,
            String extractionEngine,
            String extractionEngineVersion,
            String extractionSchemaVersion,
            int totalPages,
            int successfulPages,
            int failedPages,
            DocumentQualityStatus qualityStatus,
            List<QualityIssue> issues,
            ProbeDecision probeDecision,
            List<String> probeReasons,
            String failureStage,
            String detailCode) {
        // 空字段写成空串并生成清单
        return new ReportParseManifestRow(
                "mnf_" + Ids.newCompact(),
                reportId,
                documentHash,
                parseVersion,
                parserType,
                parserVersion,
                nullToEmpty(extractionEngine),
                nullToEmpty(extractionEngineVersion),
                nullToEmpty(extractionSchemaVersion),
                totalPages,
                successfulPages,
                failedPages,
                qualityStatus.name(),
                writeJson(issues),
                "",
                "",
                probeDecision == null ? "" : probeDecision.name(),
                writeJson(probeReasons == null ? List.of() : probeReasons),
                nullToEmpty(failureStage),
                nullToEmpty(detailCode),
                null);
    }

    /** 把对象写成 JSON。 */
    private String writeJson(Object value) {
        // 序列化
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 空串代替空值。 */
    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
