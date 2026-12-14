package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 规则执行快照的写入和查询。 */
@Mapper
public interface ReportRuleExecutionMapper {

    /** 写入一条规则执行快照。 */
    int insert(ReportRuleExecutionRow row);

    /** 列出该报告的规则执行快照。 */
    List<ReportRuleExecutionRow> listByReport(@Param("reportId") String reportId);
}