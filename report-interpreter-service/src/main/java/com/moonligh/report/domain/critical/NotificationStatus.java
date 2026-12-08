package com.moonligh.report.domain.critical;

import java.util.Set;

/**
 * 危急通知状态机（与档案 Outbox 不共用）。
 * ACCEPTED 仅表示下游通道已接受，不等于用户已读；ACKNOWLEDGED（用户确认）为 P1。
 */
public enum NotificationStatus {
    /** 已检出，尚未进入投递。 */
    DETECTED,
    /** 待人工看过才能投递。 */
    PENDING_REVIEW,
    /** 待投递。 */
    PENDING,
    /** 正在投递。 */
    SENDING,
    /** 下游已收下，不等于患者已读。 */
    ACCEPTED,
    /** 投递失败。 */
    FAILED,
    /** 等待重试。 */
    RETRYING,
    /** 患者已确认阅读。 */
    ACKNOWLEDGED,
    /** 已升级人工处理。 */
    ESCALATED;

    /** 该状态允许迁移到的下一状态。 */
    public Set<NotificationStatus> next() {
        return switch (this) {
            case DETECTED -> Set.of(PENDING_REVIEW, PENDING);
            case PENDING_REVIEW -> Set.of(PENDING, ESCALATED);
            case PENDING -> Set.of(SENDING);
            case SENDING -> Set.of(ACCEPTED, FAILED);
            case FAILED -> Set.of(RETRYING, ESCALATED, PENDING);
            case RETRYING -> Set.of(SENDING, ESCALATED, PENDING);
            case ACCEPTED -> Set.of(ACKNOWLEDGED, ESCALATED);
            case ACKNOWLEDGED -> Set.of();
            case ESCALATED -> Set.of(PENDING);
        };
    }

    public boolean canTransitionTo(NotificationStatus target) {
        return next().contains(target);
    }
}