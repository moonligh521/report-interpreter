package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 危急事件行的写入和查询。 */
@Mapper
public interface ReportCriticalEventMapper {

    /** 写入一条危急事件。 */
    int insert(ReportCriticalEventRow row);

    /** 列出该报告的危急事件。 */
    List<ReportCriticalEventRow> listByReport(@Param("reportId") String reportId);

    /** 按幂等键查询危急事件。 */
    ReportCriticalEventRow findByIdempotency(@Param("idempotencyKey") String idempotencyKey);

    /** 按事件标识查询危急事件。 */
    ReportCriticalEventRow findById(@Param("eventId") String eventId);
}