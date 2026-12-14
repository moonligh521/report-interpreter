package com.moonligh.report.domain.job;

import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportJobRow;

/**
 * 报告任务仓储端口。
 */
public interface ReportJobStore {

    /** 插入报告任务。 */
    void insert(ReportJobRow row);

    /** 按报告标识读取任务。 */
    Optional<ReportJobRow> findById(String reportId);

    /** 加行锁读取，用于串行化重解析。 */
    Optional<ReportJobRow> lockById(String reportId);

    /** 按账号和幂等键查找任务。 */
    Optional<ReportJobRow> findByIdempotency(String accountId, String idempotencyKey);

    /** 重解析开启新一代：epoch + 1。 */
    void bumpEpoch(String reportId);

    /** 仅当状态仍是读到的值时更新。更新到 1 行返回 true。 */
    boolean updateStatus(String reportId, String expectedStatus, String status);
}
