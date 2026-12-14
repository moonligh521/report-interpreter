package com.moonligh.report.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.job.ReportJobStore;

/** 报告任务的持久化实现。 */
@Component
public class ReportJobStoreImpl implements ReportJobStore {

    private final ReportJobMapper mapper;

    public ReportJobStoreImpl(ReportJobMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条报告任务。 */
    @Override
    public void insert(ReportJobRow row) {
        // 插入报告任务
        mapper.insert(row);
    }

    /** 按报告标识查询任务。 */
    @Override
    public Optional<ReportJobRow> findById(String reportId) {
        // 按报告标识查询任务
        return Optional.ofNullable(mapper.findById(reportId));
    }

    /** 按账号和幂等键查询任务。 */
    @Override
    public Optional<ReportJobRow> findByIdempotency(String accountId, String idempotencyKey) {
        // 按账号和幂等键查询任务
        return Optional.ofNullable(mapper.findByIdempotency(accountId, idempotencyKey));
    }

    /** 按报告标识锁行。 */
    @Override
    public Optional<ReportJobRow> lockById(String reportId) {
        // 按报告标识锁行
        return Optional.ofNullable(mapper.lockById(reportId));
    }

    /** 重解析时推进任务世代。 */
    @Override
    public void bumpEpoch(String reportId) {
        // 推进报告任务世代
        // 按报告标识写入新世代
        mapper.bumpEpoch(reportId);
    }

    /** 仅当状态仍是读到的值时更新。 */
    @Override
    public boolean updateStatus(String reportId, String expectedStatus, String status) {
        // 条件更新，0 行表示别的实例已经改过
        return mapper.updateStatus(reportId, expectedStatus, status) == 1;
    }
}