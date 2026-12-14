package com.moonligh.report.domain.parse;

import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportParseManifestRow;

/**
 * DocumentParseManifest 持久化端口。
 */
public interface ParseManifestStore {

    /** 写入解析清单。 */
    void insert(ReportParseManifestRow row);

    /** 按报告和解析版本查询清单。 */
    Optional<ReportParseManifestRow> find(String reportId, int parseVersion);
}
