package com.moonligh.report.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.event.ReportEventStore;

/** 报告事件的持久化实现。 */
@Component
public class ReportEventStoreImpl implements ReportEventStore {

    private final ReportEventMapper mapper;

    public ReportEventStoreImpl(ReportEventMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条报告事件。 */
    @Override
    public void insert(ReportEventRow row) {
        // 插入报告事件
        mapper.insert(row);
    }

    /** 列出序号之后且世代未过期的事件。 */
    @Override
    public List<ReportEventRow> listAfterSequence(String reportId, long afterSequence, long minEpoch) {
        // 按序号和世代查询后续事件
        return mapper.listAfterSequence(reportId, afterSequence, minEpoch);
    }

    /** 查询该任务当前最大序号。 */
    @Override
    public long maxSequence(String jobId) {
        // 查询该任务当前最大序号
        return mapper.maxSequence(jobId);
    }

    /** 按报告和事件标识查询事件。 */
    @Override
    public Optional<ReportEventRow> findByEventId(String reportId, String eventId) {
        // 按报告和事件标识查询事件
        return Optional.ofNullable(mapper.findByEventId(reportId, eventId));
    }
}
