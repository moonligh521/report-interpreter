package com.moonligh.report.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.moonligh.report.domain.review.ReviewTaskStore;

/** 复核任务的持久化实现。 */
@Component
public class ReviewTaskStoreImpl implements ReviewTaskStore {

    private final ReportReviewTaskMapper mapper;

    public ReviewTaskStoreImpl(ReportReviewTaskMapper mapper) {
        this.mapper = mapper;
    }

    /** 写入一条复核任务。 */
    @Override
    public void insert(ReportReviewTaskRow row) {
        // 插入复核任务
        mapper.insert(row);
    }

    /** 按幂等键查询复核任务。 */
    @Override
    public Optional<ReportReviewTaskRow> findByIdempotency(String idempotencyKey) {
        // 按幂等键查询复核任务
        return Optional.ofNullable(mapper.findByIdempotency(idempotencyKey));
    }
}