package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.archive.ArchiveOutboxStore;

/** 档案发件箱的持久化实现。 */
@Component
public class ArchiveOutboxStoreImpl implements ArchiveOutboxStore {

    private final ReportArchiveOutboxMapper mapper;

    public ArchiveOutboxStoreImpl(ReportArchiveOutboxMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条档案发件箱。 */
    @Override
    public void insert(ReportArchiveOutboxRow row) {
        // 插入档案发件箱
        mapper.insert(row);
    }

    /** 仅当状态和更新时间仍是读到的值时更新。 */
    @Override
    public boolean compareAndSetStatus(
            String outboxId, String expectedStatus, String status, int attemptCount, String lastErrorCode,
            Instant expectedUpdatedAt, Instant newUpdatedAt) {
        // 条件更新，0 行表示别的实例已经改过
        return mapper.compareAndSetStatus(
                outboxId, expectedStatus, status, attemptCount, lastErrorCode, expectedUpdatedAt, newUpdatedAt) == 1;
    }

    /** 发送中且更新时间没变时续租。 */
    @Override
    public boolean renewSending(String outboxId, Instant expectedUpdatedAt, Instant newUpdatedAt) {
        // 更新时间变了就说明别的实例已经续过
        return mapper.renewSending(outboxId, expectedUpdatedAt, newUpdatedAt) == 1;
    }

    /** 按事件标识查询发件箱。 */
    @Override
    public Optional<ReportArchiveOutboxRow> findByEventId(String eventId) {
        // 按事件标识查询发件箱
        return Optional.ofNullable(mapper.findByEventId(eventId));
    }

    /** 按发件箱标识查询。 */
    @Override
    public Optional<ReportArchiveOutboxRow> findById(String outboxId) {
        // 按发件箱标识查询
        return Optional.ofNullable(mapper.findById(outboxId));
    }

    /** 取该报告最近一条发件箱。 */
    @Override
    public Optional<ReportArchiveOutboxRow> findLatestByReport(String reportId) {
        // 取该报告最近一条发件箱
        return Optional.ofNullable(mapper.findLatestByReport(reportId));
    }

    /** 列出待投递，以及发送中已经超过租约的行。 */
    @Override
    public List<ReportArchiveOutboxRow> listDue(int limit, Instant staleBefore) {
        // 查询待投递和过期的发送中
        return mapper.listDue(limit, staleBefore);
    }
}
