package com.moonligh.report.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 报告任务的写入和状态更新。 */
@Mapper
public interface ReportJobMapper {

    /** 写入一条报告任务。 */
    int insert(ReportJobRow row);

    /** 按报告标识查询任务。 */
    ReportJobRow findById(@Param("reportId") String reportId);

    /** 重解析时锁行，串行化 parseVersion 分配。 */
    ReportJobRow lockById(@Param("reportId") String reportId);

    /** 按账号和幂等键查询任务。 */
    ReportJobRow findByIdempotency(
            @Param("accountId") String accountId, @Param("idempotencyKey") String idempotencyKey);

    /** 重解析开启新一代：epoch + 1，旧 epoch 的在途写入随后被拒绝。 */
    int bumpEpoch(@Param("reportId") String reportId);

    /** 仅当状态仍是读到的值时更新。 */
    int updateStatus(
            @Param("reportId") String reportId,
            @Param("expectedStatus") String expectedStatus,
            @Param("status") String status);
}