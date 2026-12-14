package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 规则汇总行的写入和查询。 */
@Mapper
public interface ReportRuleSummaryMapper {

    /** 写入一条规则汇总。 */
    int insert(ReportRuleSummaryRow row);

    /** 按报告和解析版本查询汇总。 */
    ReportRuleSummaryRow find(@Param("reportId") String reportId, @Param("parseVersion") int parseVersion);
}