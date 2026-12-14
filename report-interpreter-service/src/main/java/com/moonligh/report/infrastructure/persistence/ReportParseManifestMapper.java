package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 解析清单的写入和查询。 */
@Mapper
public interface ReportParseManifestMapper {

    /** 写入一条解析清单。 */
    int insert(ReportParseManifestRow row);

    /** 按报告和解析版本查询清单。 */
    ReportParseManifestRow findByReportVersion(
            @Param("reportId") String reportId, @Param("parseVersion") int parseVersion);
}
