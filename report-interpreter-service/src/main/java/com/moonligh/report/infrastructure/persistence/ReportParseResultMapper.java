package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 解析结果的写入和查询。 */
@Mapper
public interface ReportParseResultMapper {

    /** 写入一条解析结果。 */
    int insert(ReportParseResultRow row);

    /** 把该报告先前的解析结果标为非当前。 */
    int deactivatePrevious(@Param("reportId") String reportId);

    /** 查询该报告当前生效的解析结果。 */
    ReportParseResultRow findActive(@Param("reportId") String reportId);

    /** 按报告和请求键查询解析结果。 */
    ReportParseResultRow findByRequestKey(
            @Param("reportId") String reportId, @Param("requestKey") String requestKey);

    /** 查询该报告的最大解析版本。 */
    int maxVersion(@Param("reportId") String reportId);
}