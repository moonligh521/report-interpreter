package com.moonligh.report.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    /** 以默认通道派发到期（PENDING / RETRYING / FAILED）的通知。 */
    @Transactional
    public List<CriticalNotificationOutboxRow> dispatchDue(Instant now, int limit) {
        return manager.dispatchDue(now, limit, defaultSender);
    }

    /** 派发到期（PENDING / RETRYING / FAILED）的通知。 */
    @Transactional
    public List<CriticalNotificationOutboxRow> dispatchDue(Instant now, int limit, CriticalNotificationSender sender) {
        return manager.dispatchDue(now, limit, sender);
    }

    /** 定向派发一条已到期的通知。 */
    @Transactional
    public CriticalNotificationOutboxRow dispatch(String outboxId, Instant now, CriticalNotificationSender sender) {
        return manager.dispatch(outboxId, now, sender);
    }

    /** 人工复核确认后放行 PENDING_REVIEW 通知。 */
    @Transactional
    public CriticalNotificationOutboxRow releaseAfterReview(String outboxId) {
        return manager.releaseAfterReview(outboxId);
    }

    /**
     * 补偿：ESCALATED → PENDING（重置次数）；FAILED / RETRYING 需 force；PENDING 幂等。
     */
    @Transactional
    public CriticalNotificationOutboxRow compensate(String outboxId, boolean force) {
        return manager.compensate(outboxId, force);
    }
}
