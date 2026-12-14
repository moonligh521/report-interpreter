package com.moonligh.report.domain.review;

import java.util.Optional;

import com.moonligh.report.infrastructure.persistence.ReportReviewTaskRow;

/**
 * 人工复核任务仓储端口。
 */
public interface ReviewTaskStore {

    /** 插入人工复核任务。 */
    void insert(ReportReviewTaskRow row);

    /** 按幂等键查找复核任务。 */
    Optional<ReportReviewTaskRow> findByIdempotency(String idempotencyKey);
}
