package com.moonligh.report.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;

/**
 * 危急通知派发、补偿与放行的事务边界。默认走装配的 CriticalNotificationSender；
 * 带 sender 的重载供测试替换失败通道。
 */
@Service
public class CriticalNotificationService {

    private final CriticalNotificationManager manager;
    private final CriticalNotificationSender defaultSender;

    public CriticalNotificationService(CriticalNotificationManager manager, CriticalNotificationSender defaultSender) {
        this.manager = manager;
        this.defaultSender = defaultSender;
    }

    /** 以默认通道派发到期通知。领取提交后再发送。 */
    public List<CriticalNotificationOutboxRow> dispatchDue(Instant now, int limit) {
        // 用默认通道派发到期通知
        return dispatchDue(now, limit, defaultSender);
    }

    /** 派发到期通知。发送中超过读超时可被别的实例再领。 */
    public List<CriticalNotificationOutboxRow> dispatchDue(
            Instant now, int limit, CriticalNotificationSender sender) {
        // 租约用单条读超时
        return manager.dispatchDue(now, limit, sender, Duration.ofMillis(DispatchBatch.READ_TIMEOUT_MS));
    }

    /** 定向派发一条已到期的通知。 */
    public CriticalNotificationOutboxRow dispatch(String outboxId, Instant now, CriticalNotificationSender sender) {
        // 派发这一条到期通知
        return manager.dispatch(outboxId, now, sender, Duration.ofMillis(DispatchBatch.READ_TIMEOUT_MS));
    }

    /** 人工复核确认后放行 PENDING_REVIEW 通知。 */
    @Transactional
    public CriticalNotificationOutboxRow releaseAfterReview(String outboxId) {
        // 复核通过后放行
        return manager.releaseAfterReview(outboxId);
    }

    /**
     * 补偿：ESCALATED → PENDING（重置次数）；FAILED / RETRYING 需 force；PENDING 幂等。
     */
    @Transactional
    public CriticalNotificationOutboxRow compensate(String outboxId, boolean force) {
        // 按补偿规则拉回待投递
        return manager.compensate(outboxId, force);
    }
}
