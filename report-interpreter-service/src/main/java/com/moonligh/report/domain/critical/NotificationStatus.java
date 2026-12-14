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
        // 按当前状态给出可迁移集合。
        return switch (this) {
            // 已检出可待复核或待投递。
            case DETECTED -> Set.of(PENDING_REVIEW, PENDING);
            // 待复核可放行或升级。
            case PENDING_REVIEW -> Set.of(PENDING, ESCALATED);
            // 待投递进入发送中。
            case PENDING -> Set.of(SENDING);
            // 发送中可被收下、等待重试或升级。失败不再单独落成可再领的状态。
            case SENDING -> Set.of(ACCEPTED, RETRYING, ESCALATED);
            // 失败可重试、升级或拉回待投递。
            case FAILED -> Set.of(RETRYING, ESCALATED, PENDING);
            // 等待重试可再发送、升级或拉回。
            case RETRYING -> Set.of(SENDING, ESCALATED, PENDING);
            // 已收下可确认或升级。
            case ACCEPTED -> Set.of(ACKNOWLEDGED, ESCALATED);
            // 已确认不再迁移。
            case ACKNOWLEDGED -> Set.of();
            // 已升级只能拉回待投递。
            case ESCALATED -> Set.of(PENDING);
            // 没写明的状态拒绝
            default -> throw new IllegalStateException("未处理的通知状态");
        };
    }

    /** 判断能否迁到目标状态。 */
    public boolean canTransitionTo(NotificationStatus target) {
        // 目标在允许的下一状态里才可迁。
        return next().contains(target);
    }
}
