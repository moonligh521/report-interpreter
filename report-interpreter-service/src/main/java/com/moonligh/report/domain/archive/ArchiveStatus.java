package com.moonligh.report.domain.archive;

import java.util.Set;

/**
 * 档案 Outbox 状态机（与危急通知 NotificationStatus 不共用）。
 * SUCCESS 仅表示档案消费方已落地；与解读 COMPLETED、危急已读互相独立。
 * DEAD 为投递次数用尽，只能经补偿接口拉回 PENDING。
 */
public enum ArchiveStatus {
    /** 待投递。 */
    PENDING,
    /** 已领取，正在投递。 */
    SENDING,
    /** 投递失败，还可以重试。 */
    FAILED,
    /** 档案侧已经收下。 */
    SUCCESS,
    /** 次数用尽，只能经补偿重新待发。 */
    DEAD;

    /** 当前状态允许到达的下一状态。 */
    public Set<ArchiveStatus> next() {
        // 按当前状态给出可迁移集合。
        return switch (this) {
            // 待投递先被领走。
            case PENDING -> Set.of(SENDING);
            // 发送中可成功、失败、终止，或拉回待投递。
            case SENDING -> Set.of(SUCCESS, FAILED, DEAD, PENDING);
            // 失败先被领走，也可拉回待投递。
            case FAILED -> Set.of(SENDING, PENDING);
            // 终止只能回到待投递。
            case DEAD -> Set.of(PENDING);
            // 成功不再迁移。
            case SUCCESS -> Set.of();
            // 没写明的状态拒绝
            default -> throw new IllegalStateException("未处理的档案状态");
        };
    }

    /** 判断能否迁到目标状态。 */
    public boolean canTransitionTo(ArchiveStatus target) {
        // 目标在允许的下一状态里才可迁。
        return next().contains(target);
    }
}
