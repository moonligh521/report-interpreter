package com.moonligh.report.infrastructure.persistence;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 危急通知发件箱的写入和查询。 */
@Mapper
public interface ReportCriticalNotificationOutboxMapper {

    /** 写入一条危急通知。 */
    int insert(CriticalNotificationOutboxRow row);

    /** 更新通知投递状态。 */
    int updateStatus(CriticalNotificationOutboxRow row);

    /** 仅当状态和重试时间仍是读到的值时更新。 */
    int compareAndSet(
            @Param("row") CriticalNotificationOutboxRow row,
            @Param("expectedStatus") String expectedStatus,
            @Param("expectedNextRetryAt") Instant expectedNextRetryAt);

    /** 发送中且重试时间没变时续租。 */
    int renewSending(
            @Param("outboxId") String outboxId,
            @Param("expectedNextRetryAt") Instant expectedNextRetryAt,
            @Param("leaseUntil") Instant leaseUntil);

    /** 按事件标识确认已读。 */
    int ack(@Param("eventId") String eventId, @Param("acknowledgedAt") Instant acknowledgedAt);

    /** 列出到达重试时间的通知。 */
    List<CriticalNotificationOutboxRow> listRetryDue(@Param("now") Instant now, @Param("limit") int limit);

    /** 按事件标识查询通知。 */
    CriticalNotificationOutboxRow findByEvent(@Param("eventId") String eventId);

    /** 按发件箱标识查询通知。 */
    CriticalNotificationOutboxRow findById(@Param("outboxId") String outboxId);
}