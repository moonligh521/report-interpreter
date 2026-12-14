package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 档案发件箱的写入和查询。 */
@Mapper
public interface ReportArchiveOutboxMapper {

    /** 写入一条档案发件箱。 */
    int insert(ReportArchiveOutboxRow row);

    /** 更新投递状态、尝试次数和错误码。 */
    int updateStatus(
            @Param("outboxId") String outboxId,
            @Param("status") String status,
            @Param("attemptCount") int attemptCount,
            @Param("lastErrorCode") String lastErrorCode);

    /** 仅当状态和更新时间仍是读到的值时更新。 */
    int compareAndSetStatus(
            @Param("outboxId") String outboxId,
            @Param("expectedStatus") String expectedStatus,
            @Param("status") String status,
            @Param("attemptCount") int attemptCount,
            @Param("lastErrorCode") String lastErrorCode,
            @Param("expectedUpdatedAt") Instant expectedUpdatedAt,
            @Param("newUpdatedAt") Instant newUpdatedAt);

    /** 发送中且更新时间没变时续租。 */
    int renewSending(
            @Param("outboxId") String outboxId,
            @Param("expectedUpdatedAt") Instant expectedUpdatedAt,
            @Param("newUpdatedAt") Instant newUpdatedAt);

    /** 按事件标识查询发件箱。 */
    ReportArchiveOutboxRow findByEventId(@Param("eventId") String eventId);

    /** 按发件箱标识查询。 */
    ReportArchiveOutboxRow findById(@Param("outboxId") String outboxId);

    /** 取该报告最近一条发件箱。 */
    ReportArchiveOutboxRow findLatestByReport(@Param("reportId") String reportId);

    /** 待投递，以及发送中已经超过租约的行。 */
    List<ReportArchiveOutboxRow> listDue(@Param("limit") int limit, @Param("staleBefore") Instant staleBefore);
}
