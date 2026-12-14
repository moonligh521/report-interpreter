package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 指标行的批量写入和查询。 */
@Mapper
public interface ReportIndicatorMapper {

    /** 批量写入指标行。 */
    int batchInsert(@Param("rows") List<ReportIndicatorRow> rows);

    /** 按解析结果列出指标。 */
    List<ReportIndicatorRow> listByParseResult(@Param("parseResultId") String parseResultId);
}