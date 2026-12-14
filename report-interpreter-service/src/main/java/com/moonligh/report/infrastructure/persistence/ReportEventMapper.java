package com.moonligh.report.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 报告事件行的写入和查询。 */
@Mapper
public interface ReportEventMapper {

    /** 写入一条报告事件。 */
    int insert(ReportEventRow row);

    /** 只返回 epoch 不低于 minEpoch 的事件，旧 epoch 事件不再对外回放。 */
    List<ReportEventRow> listAfterSequence(
            @Param("reportId") String reportId,
            @Param("afterSequence") long afterSequence,
            @Param("minEpoch") long minEpoch);

    /** 该任务当前最大序号；无事件时为 0。 */
    long maxSequence(@Param("jobId") String jobId);

    /** 按报告和事件标识查询事件。 */
    ReportEventRow findByEventId(@Param("reportId") String reportId, @Param("eventId") String eventId);
}
