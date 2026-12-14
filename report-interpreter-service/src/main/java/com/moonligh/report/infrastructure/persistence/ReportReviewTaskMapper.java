package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 复核任务的写入和状态更新。 */
@Mapper
public interface ReportReviewTaskMapper {

    /** 写入一条复核任务。 */
    int insert(ReportReviewTaskRow row);

    /** 按幂等键查询复核任务。 */
    ReportReviewTaskRow findByIdempotency(@Param("idempotencyKey") String idempotencyKey);

    /** 按任务标识查询复核任务。 */
    ReportReviewTaskRow findById(@Param("reviewTaskId") String reviewTaskId);

    /** 仅当状态仍是读到的值时更新。 */
    int updateStatus(
            @Param("reviewTaskId") String reviewTaskId,
            @Param("expectedStatus") String expectedStatus,
            @Param("status") String status);

    /** 仅当状态仍是读到的值时写下结案内容和结案幂等键。 */
    int resolve(
            @Param("reviewTaskId") String reviewTaskId,
            @Param("expectedStatus") String expectedStatus,
            @Param("status") String status,
            @Param("resolution") String resolution,
            @Param("note") String note,
            @Param("resolveIdempotencyKey") String resolveIdempotencyKey);
}