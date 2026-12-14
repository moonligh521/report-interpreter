package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 追问答复行的写入和查询。 */
@Mapper
public interface ReportQuestionMapper {

    /** 写入一条追问答复。 */
    int insert(ReportQuestionRow row);

    /** 按报告和幂等键查询答复。 */
    ReportQuestionRow findByIdempotency(@Param("reportId") String reportId, @Param("idempotencyKey") String idempotencyKey);
}
