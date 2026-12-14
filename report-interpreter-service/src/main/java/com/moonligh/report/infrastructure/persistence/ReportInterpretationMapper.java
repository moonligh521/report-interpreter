package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 解读行的写入和查询。 */
@Mapper
public interface ReportInterpretationMapper {

    /** 写入一条解读。 */
    int insert(ReportInterpretationRow row);

    /** 按解读标识查询。 */
    ReportInterpretationRow findById(@Param("interpretationId") String interpretationId);

    /** 按报告和幂等键查询解读。 */
    ReportInterpretationRow findByIdempotency(
            @Param("reportId") String reportId, @Param("idempotencyKey") String idempotencyKey);

    /** 取该报告最新一条解读。 */
    ReportInterpretationRow findLatestByReport(@Param("reportId") String reportId);
}
