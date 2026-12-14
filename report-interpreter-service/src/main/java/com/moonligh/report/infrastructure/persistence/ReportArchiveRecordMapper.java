package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 档案落地记录的写入和查询。 */
@Mapper
public interface ReportArchiveRecordMapper {

    /** 写入一条档案落地记录。 */
    int insert(ReportArchiveRecordRow row);

    /** 按事件标识查询档案记录。 */
    ReportArchiveRecordRow findByEventId(@Param("eventId") String eventId);

    /** 统计该报告的档案条数。 */
    int countByReport(@Param("reportId") String reportId);
}
