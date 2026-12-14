package com.moonligh.report.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.parse.ParseManifestStore;

/** 解析清单的持久化实现。 */
@Component
public class ParseManifestStoreImpl implements ParseManifestStore {

    private final ReportParseManifestMapper mapper;

    public ParseManifestStoreImpl(ReportParseManifestMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条解析清单。 */
    @Override
    public void insert(ReportParseManifestRow row) {
        // 插入解析清单
        mapper.insert(row);
    }

    /** 按报告和解析版本查询清单。 */
    @Override
    public Optional<ReportParseManifestRow> find(String reportId, int parseVersion) {
        // 按报告和解析版本查询清单
        return Optional.ofNullable(mapper.findByReportVersion(reportId, parseVersion));
    }
}
