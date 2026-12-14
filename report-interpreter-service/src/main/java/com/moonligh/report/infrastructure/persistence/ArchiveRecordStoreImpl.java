package com.moonligh.report.infrastructure.persistence;

import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import com.moonligh.report.domain.archive.ArchiveRecordStore;

/** 档案落地记录的持久化实现。 */
@Component
public class ArchiveRecordStoreImpl implements ArchiveRecordStore {

    private final ReportArchiveRecordMapper mapper;

    public ArchiveRecordStoreImpl(ReportArchiveRecordMapper mapper) {
        this.mapper = mapper;
    }

    /** 同一事件不存在时写入档案记录。 */
    @Override
    public boolean insertIfAbsent(ReportArchiveRecordRow row) {
        // 同一事件已存在则不再写入
        if (mapper.findByEventId(row.eventId()) != null) {
            return false;
        }
        // 按事件标识写入档案记录
        try {
            // 主键冲突视为已经写入
            mapper.insert(row);
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }

    /** 按事件标识查询档案记录。 */
    @Override
    public Optional<ReportArchiveRecordRow> findByEventId(String eventId) {
        // 按事件标识查询档案记录
        return Optional.ofNullable(mapper.findByEventId(eventId));
    }

    /** 统计该报告的档案条数。 */
    @Override
    public int countByReport(String reportId) {
        // 统计该报告的档案条数
        return mapper.countByReport(reportId);
    }
}
