package com.moonligh.report.domain.critical;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportCriticalEventRow;
import com.moonligh.consult.framework.Ids;

/**
 * 危急事件登记与通知状态机驱动。
 * 事件一旦登记（DETECTED）即独立存在，不依赖 RAG/LLM，也不被后续解读覆盖；
 * 通知失败进入 FAILED → RETRYING（指数退避），超过上限升级为 ESCALATED。
 * 事务由应用服务负责。
 */
public final class CriticalNotificationManager {

    /** 事件已检出状态名。 */
    public static final String EVENT_DETECTED = "DETECTED";
    /** 默认投递通道。 */
    public static final String DEFAULT_CHANNEL = "IN_APP";

    /** 退避基数，30 秒。 */
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    /** 退避上限，1 小时。 */
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);

    /** 危急事件仓储。 */
    private final CriticalEventStore store;
    /** 投递次数上限。 */
    private final int maxAttempts;
    /** 升级策略版本。 */
    private final String escalationPolicyVersion;

    public CriticalNotificationManager(CriticalEventStore store, int maxAttempts, String escalationPolicyVersion) {
        this.store = store;
        this.maxAttempts = maxAttempts;
        this.escalationPolicyVersion = escalationPolicyVersion;
    }

    /**
     * 登记危急事件与通知 Outbox（幂等：同一危急事实只落一次）。
     * deliverable=false（身份/覆盖/适用性未确认）→ PENDING_REVIEW，否则 PENDING。
     */
    public RegisteredCriticalEvent register(CriticalDetection d, boolean deliverable) {
        // 用同一危急事实做幂等键。
        String key = idempotencyKey(d);
        // 查是否已登记。
        Optional<ReportCriticalEventRow> existing = store.findEventByIdempotency(key);
        // 已登记则复用，不重复建事件。
        if (existing.isPresent()) {
            // 返回已有事件。
            return reuse(existing.get());
        }
        // 生成新事件标识。
        String eventId = "evt_" + Ids.newCompact();
        // 组装已检出事件。
        ReportCriticalEventRow event = new ReportCriticalEventRow(
                eventId, d.reportId(), d.parseVersion(), d.canonicalCode(), d.criticalLevel(),
                EVENT_DETECTED, d.detectionTime(), key);
        // 不可投递则待复核，否则待投递。
        NotificationStatus initial = deliverable ? NotificationStatus.PENDING : NotificationStatus.PENDING_REVIEW;
        // 组装通知 Outbox。
        CriticalNotificationOutboxRow outbox = new CriticalNotificationOutboxRow(
                "obx_" + Ids.newCompact(), eventId, initial.name(),
                DEFAULT_CHANNEL, "notify:" + key + ":" + DEFAULT_CHANNEL, 0, null, null, null, null,
                this.escalationPolicyVersion);
        // 写入危急事件。
        try {
            store.insertEvent(event);
            // 写入通知 Outbox。
            store.insertOutbox(outbox);
            // 返回本次新建的登记结果。
            return new RegisteredCriticalEvent(event, outbox, true);
        } catch (DuplicateKeyException ex) {
            // 别的实例已登记同一事实，读回那一条。
            return reuse(store.findEventByIdempotency(key).orElseThrow(() -> ex));
        }
    }

    /** 人工确认后放行：PENDING_REVIEW → PENDING。 */
    public CriticalNotificationOutboxRow releaseAfterReview(String outboxId) {
        // 读取通知行。
        CriticalNotificationOutboxRow row = require(outboxId);
        // 复核通过后改为待投递。
        return requireSaved(save(row, NotificationStatus.PENDING, row.attemptCount(), null, row.lastErrorCode(), null,
                row.acknowledgedAt()));
    }

    /**
     * 患者端已读确认：仅 ACCEPTED → ACKNOWLEDGED（M-R4）。不等于医院危急制度完成。
     */
    public CriticalNotificationOutboxRow acknowledge(String eventId, Instant acknowledgedAt) {
        // 按事件读取通知，没有则拒绝。
        CriticalNotificationOutboxRow row = store.findOutboxByEvent(eventId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "通知记录不存在"));
        // 未给出时间则用当前时间。
        Instant at = acknowledgedAt == null ? Instant.now() : acknowledgedAt;
        // 记为患者已确认。
        return requireSaved(save(row, NotificationStatus.ACKNOWLEDGED, row.attemptCount(), null, row.lastErrorCode(),
                row.deliveredAt(), at));
    }

    /**
     * 派发到期通知：PENDING/RETRYING/FAILED → SENDING → ACCEPTED，或 FAILED → RETRYING/ESCALATED。
     * 返回本次处理后的 Outbox 行。
     */
    public List<CriticalNotificationOutboxRow> dispatchDue(
            Instant now, int limit, CriticalNotificationSender sender, Duration lease) {
        // 取出到期通知，领到的才派发。
        return store.listRetryDue(now, limit).stream()
                .map(row -> dispatchOne(row, now, sender, lease))
                .filter(row -> row != null)
                .toList();
    }

    /** 派发指定通知（须处于 PENDING/RETRYING/FAILED 且已到期），用于定向重试与测试。 */
    public CriticalNotificationOutboxRow dispatch(
            String outboxId, Instant now, CriticalNotificationSender sender, Duration lease) {
        // 读取指定通知。
        CriticalNotificationOutboxRow row = require(outboxId);
        // 未到重试时间则拒绝。发送中的过期租约允许再领。
        // 租约还没到的发送中不能再领。
        if (NotificationStatus.SENDING.name().equals(row.notificationStatus())
                && row.nextRetryAt() != null && row.nextRetryAt().isAfter(now)) {
            throw new IllegalStateException("通知正在投递");
        }
        // 未到重试时间则拒绝。
        if (!NotificationStatus.SENDING.name().equals(row.notificationStatus())
                && row.nextRetryAt() != null && row.nextRetryAt().isAfter(now)) {
            throw new IllegalStateException("未到重试时间");
        }
        // 派发这一条。
        CriticalNotificationOutboxRow sent = dispatchOne(row, now, sender, lease);
        // 没领到说明别的实例已经领走。
        if (sent == null) {
            throw new IllegalStateException("通知已被其他实例领取");
        }
        return sent;
    }

    /** 单条派发：进入发送中，按通道结果落到已接受、重试或升级。 */
    private CriticalNotificationOutboxRow dispatchOne(
            CriticalNotificationOutboxRow row, Instant now, CriticalNotificationSender sender, Duration lease) {
        // 读取对应危急事件，没有则拒绝。
        ReportCriticalEventRow event = store.findEventById(row.eventId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "危急事件不存在"));
        // 读出当前通知状态。
        NotificationStatus current = NotificationStatus.valueOf(row.notificationStatus());
        // 从当前行开始迁移。
        CriticalNotificationOutboxRow sending = row;
        // 租约到期的发送中只续租，不再改状态。
        if (current == NotificationStatus.SENDING) {
            sending = renewSending(row, now.plus(lease));
            // 没续到就让别的实例去发
            if (sending == null) {
                return null;
            }
        } else {
            // 失败且已到期时先回到等待重试。
            if (current == NotificationStatus.FAILED) {
                // FAILED 且已到期：先回到 RETRYING 再发送，保持状态机合法。
                sending = save(sending, NotificationStatus.RETRYING, row.attemptCount(), now, row.lastErrorCode(), null,
                        row.acknowledgedAt());
                // 没改到就让别的实例去发
                if (sending == null) {
                    return null;
                }
            }
            // 进入发送中，并占住读超时这段租约。
            sending = save(sending, NotificationStatus.SENDING, sending.attemptCount(), now.plus(lease),
                    sending.lastErrorCode(), null, sending.acknowledgedAt());
            // 没进入发送中就让别的实例去发
            if (sending == null) {
                return null;
            }
        }
        // 调用通道投递。
        DeliveryResult result = sender.send(new CriticalNotificationMessage(
                sending.outboxId(), event.eventId(), event.reportId(), event.canonicalCode(),
                event.criticalLevel(), sending.deliveryChannel(), sending.idempotencyKey()));
        // 本次计入一次尝试。
        int attempts = sending.attemptCount() + 1;
        // 通道接受则记已收下。
        if (result.accepted()) {
            // 落到已接受并记下投递时间。
            return requireSaved(save(sending, NotificationStatus.ACCEPTED, attempts, null, null, now,
                    sending.acknowledgedAt()));
        }
        // 次数用尽则一次写成已升级，否则一次写成等待重试。不先落成可再领的失败。
        if (attempts >= maxAttempts) {
            return requireSaved(save(sending, NotificationStatus.ESCALATED, attempts, null, result.errorCode(), null,
                    sending.acknowledgedAt()));
        }
        return requireSaved(save(sending, NotificationStatus.RETRYING, attempts, now.plus(backoff(attempts)),
                result.errorCode(), null, sending.acknowledgedAt()));
    }

    /** 第 n 次失败后的退避：30s * 2^(n-1)，封顶 1 小时。 */
    public static Duration backoff(int attempts) {
        // 按失败次数计算指数。
        long factor = 1L << Math.min(Math.max(attempts - 1, 0), 20);
        // 基数乘上指数。
        Duration d = BASE_BACKOFF.multipliedBy(factor);
        // 超过一小时则封顶。
        return d.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : d;
    }

    /** 复用已登记事件及其通知行。 */
    private RegisteredCriticalEvent reuse(ReportCriticalEventRow event) {
        // 读取该事件的通知，缺失则拒绝。
        CriticalNotificationOutboxRow outbox = store.findOutboxByEvent(event.eventId())
                .orElseThrow(() -> new IllegalStateException("危急事件缺少通知 Outbox"));
        // 返回未新建的登记结果。
        return new RegisteredCriticalEvent(event, outbox, false);
    }

    /** 按标识读取通知，不存在则拒绝。 */
    private CriticalNotificationOutboxRow require(String outboxId) {
        // 查不到则拒绝。
        return store.findOutboxById(outboxId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "通知记录不存在"));
    }

    /** 发送中续上租约。没续到返回空。 */
    private CriticalNotificationOutboxRow renewSending(CriticalNotificationOutboxRow row, Instant leaseUntil) {
        // 租约收到毫秒，和库里的精度一致。
        Instant until = leaseUntil.truncatedTo(ChronoUnit.MILLIS);
        // 状态仍是发送中，只推后重试时间。
        // 重试时间变了就说明别的实例已经续过。
        if (!store.renewSending(row.outboxId(), row.nextRetryAt(), until)) {
            return null;
        }
        return new CriticalNotificationOutboxRow(
                row.outboxId(), row.eventId(), row.notificationStatus(), row.deliveryChannel(), row.idempotencyKey(),
                row.attemptCount(), until, row.lastErrorCode(), row.deliveredAt(), row.acknowledgedAt(),
                row.escalationPolicyVersion());
    }

    /** 写回失败说明状态已被别的实例改掉。 */
    private static CriticalNotificationOutboxRow requireSaved(CriticalNotificationOutboxRow saved) {
        // 写回失败说明状态已被别的实例改掉
        if (saved == null) {
            throw new IllegalStateException("通知状态在投递期间被其他实例改掉");
        }
        return saved;
    }

    /** 校验迁移合法后落库并返回新行。没更新到返回空。 */
    private CriticalNotificationOutboxRow save(
            CriticalNotificationOutboxRow row, NotificationStatus target, int attempts,
            Instant nextRetryAt, String lastErrorCode, Instant deliveredAt, Instant acknowledgedAt) {
        // 读出迁移前状态。
        NotificationStatus from = NotificationStatus.valueOf(row.notificationStatus());
        // 不允许的迁移直接拒绝。
        if (!from.canTransitionTo(target)) {
            // 抛出非法迁移。
            throw new IllegalStateException("非法通知状态迁移：" + from + " -> " + target);
        }
        // 组装更新后的通知行。
        Instant storedNext = nextRetryAt == null ? null : nextRetryAt.truncatedTo(ChronoUnit.MILLIS);
        Instant storedDelivered = deliveredAt == null ? null : deliveredAt.truncatedTo(ChronoUnit.MILLIS);
        Instant storedAck = acknowledgedAt == null ? null : acknowledgedAt.truncatedTo(ChronoUnit.MILLIS);
        CriticalNotificationOutboxRow updated = new CriticalNotificationOutboxRow(
                row.outboxId(), row.eventId(), target.name(), row.deliveryChannel(), row.idempotencyKey(),
                attempts, storedNext, lastErrorCode, storedDelivered, storedAck,
                row.escalationPolicyVersion());
        // 仅当状态和这次读到的重试时间都没变时写回。
        boolean updatedRows = store.compareAndSetOutbox(updated, from.name(), row.nextRetryAt());
        // 没更新到说明重试时间已经变了
        if (!updatedRows) {
            return null;
        }
        // 返回更新后的行。
        return updated;
    }

    /** 补偿拉回待投递：已升级可直接拉回，失败或重试中须强制。 */
    public CriticalNotificationOutboxRow compensate(String outboxId, boolean force) {
        // 读取通知行。
        CriticalNotificationOutboxRow row = require(outboxId);
        // 读出当前状态。
        NotificationStatus current = NotificationStatus.valueOf(row.notificationStatus());
        // 按状态决定能否补偿。
        return switch (current) {
            // 已是待投递则原样返回。
            case PENDING -> row;
            // 已升级则重置为待投递。
            case ESCALATED -> requireSaved(save(row, NotificationStatus.PENDING, 0, null, row.lastErrorCode(),
                    row.deliveredAt(), row.acknowledgedAt()));
            // 失败或重试中须强制才拉回。
            case FAILED, RETRYING -> {
                // 未强制则拒绝拉回。
                if (!force) {
                    // 抛出仍在重试。
                    throw new BusinessException(ErrorCode.PARAM_INVALID, "仍在重试中，需 force 才能补偿");
                }
                // 强制重置为待投递。
                yield requireSaved(save(row, NotificationStatus.PENDING, 0, null, row.lastErrorCode(),
                        row.deliveredAt(), row.acknowledgedAt()));
            }
            // 其余状态不可补偿。
            case ACCEPTED, ACKNOWLEDGED, SENDING, PENDING_REVIEW, DETECTED ->
                    throw new BusinessException(ErrorCode.PARAM_INVALID, "当前状态不可补偿: " + current);
            // 没写明的状态拒绝
            default -> throw new IllegalStateException("未处理的通知状态");
        };
    }

    /** 同一危急事实：同报告、同项目、同方向、同数值。跨 parseVersion 重解析不重复建事件。 */
    public static String idempotencyKey(CriticalDetection d) {
        // 用报告、项目、方向和数值拼同一危急事实。
        return "crit:" + d.reportId() + ":" + d.canonicalCode() + ":" + d.criticalLevel() + ":" + d.valueText();
    }
}
