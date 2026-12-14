package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 报告修订行的写入和查询。 */
@Mapper
public interface ReportCorrectionMapper {

    /** 写入一条修订记录。 */
    int insert(ReportCorrectionRow row);

    /** 按幂等键查询修订。 */
    ReportCorrectionRow findByIdempotency(@Param("idempotencyKey") String idempotencyKey);
}
