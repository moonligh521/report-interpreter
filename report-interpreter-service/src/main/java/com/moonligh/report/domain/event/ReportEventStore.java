package com.moonligh.report.domain.event;

import java.util.List;
import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportEventRow;

/**
 * SSE 事件仓储端口（DB 为准，Redis 仅加速，不在本端口内）。
 */
public interface ReportEventStore {

    /** 插入一条报告事件。 */
    void insert(ReportEventRow row);

    /** 列出某序号之后、且不早于最小代次的事件。 */
    List<ReportEventRow> listAfterSequence(String reportId, long afterSequence, long minEpoch);

    /** 读取任务当前最大事件序号。 */
    long maxSequence(String jobId);

    /** 按报告和事件标识查找。 */
    Optional<ReportEventRow> findByEventId(String reportId, String eventId);
}
