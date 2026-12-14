package com.moonligh.report.domain.archive;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.msg.ArchiveOutboxMessage;
import com.moonligh.report.common.PayloadJson;
import com.moonligh.report.domain.rule.IdentityStatus;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.consult.framework.Ids;

/**
 * 档案 Outbox 驱动：入队（按 eventId 幂等）→ 投递（PENDING/FAILED → SUCCESS | FAILED | DEAD）→ 补偿（DEAD → PENDING）。
 * 事务由应用服务负责。日志与异常信息不带指标内容。
 */
public final class ArchiveOutboxManager {

    /** 档案 Outbox 当前载荷版本。 */
    public static final String SCHEMA_VERSION = "1";
    /** 身份不符时的终止错误码。 */
    public static final String ERR_IDENTITY = "IDENTITY_NOT_MATCHED";
    /** 通道抛错时的失败错误码。 */
    public static final String ERR_SENDER = "SENDER_ERROR";

    /** 档案 Outbox 仓储。 */
    private final ArchiveOutboxStore store;
    /** 投递次数上限。 */
    private final int maxAttempts;

    public ArchiveOutboxManager(ArchiveOutboxStore store, int maxAttempts) {
        this.store = store;
        this.maxAttempts = maxAttempts;
    }

    /** 入队：同一 eventId 只落一行，重复入队返回已有行。 */
    public ReportArchiveOutboxRow enqueue(ArchiveOutboxMessage message) {
        // 同一事件已入队则复用，否则新插入一行。
        return store.findByEventId(message.eventId()).orElseGet(() -> insertOrReuse(message));
    }

    /** 同一事件已存在时读回那一行。 */
    private ReportArchiveOutboxRow insertOrReuse(ArchiveOutboxMessage message) {
        // 组装待投递的档案行。
        ReportArchiveOutboxRow row = new ReportArchiveOutboxRow(
                "aob_" + Ids.newCompact(), message.reportId(), message.eventId(),
                message.schemaVersion(), ArchiveStatus.PENDING.name(), 0, null,
                PayloadJson.write(message), null, null);
        // 写入档案 Outbox。
        try {
            store.insert(row);
            // 返回新插入的行。
            return row;
        } catch (DuplicateKeyException ex) {
            // 别的实例已插入同一事件，读回那一行。
            return store.findByEventId(message.eventId()).orElseThrow(() -> ex);
        }
    }

    /** 拉取到期待投递行并逐条投递。别的实例领走的跳过。 */
    public List<ReportArchiveOutboxRow> dispatchDue(int limit, ArchiveSender sender, Instant staleBefore) {
        // 查出到期行，领到的才投递。
        return store.listDue(limit, staleBefore).stream()
                .map(r -> dispatchOne(r, sender))
                .filter(r -> r != null)
                .toList();
    }

    /** 派发指定 Outbox（须 PENDING / FAILED / 过期的发送中）。 */
    public ReportArchiveOutboxRow dispatch(String outboxId, ArchiveSender sender) {
        // 校验存在后投递这一行。
        ReportArchiveOutboxRow sent = dispatchOne(require(outboxId), sender);
        // 没领到说明别的实例已经领走。
        if (sent == null) {
            throw new IllegalStateException("档案已被其他实例领取");
        }
        return sent;
    }

    /** 投递一行：校验状态和身份，再按结果落成功、失败或终止。 */
    private ReportArchiveOutboxRow dispatchOne(ReportArchiveOutboxRow row, ArchiveSender sender) {
        // 读出当前状态。
        ArchiveStatus current = ArchiveStatus.valueOf(row.status());
        // 不是待投递、失败或发送中则拒绝。
        if (current != ArchiveStatus.PENDING && current != ArchiveStatus.FAILED && current != ArchiveStatus.SENDING) {
            // 抛出不可投递。
            throw new IllegalStateException("档案 Outbox 当前状态不可投递：" + current);
        }
        // 先领走，0 行就让别的实例去发。
        ReportArchiveOutboxRow claimed = claim(row, current);
        // 没领到就让别的实例去发
        if (claimed == null) {
            return null;
        }
        // 还原投递载荷。
        ArchiveOutboxMessage message = PayloadJson.read(claimed.payloadJson(), ArchiveOutboxMessage.class);
        // 本次计入一次尝试。
        int attempts = claimed.attemptCount() + 1;
        // 身份不是相符则直接终止。
        if (!IdentityStatus.MATCHED.name().equals(message.identityStatus())) {
            // 非 MATCHED 永不投递：直接终止，不占用重试。
            return requireSaved(save(claimed, ArchiveStatus.DEAD, attempts, ERR_IDENTITY));
        }
        // 准备接收通道结果。
        ArchiveDeliveryResult result;
        // 调用通道，抛错则记为发送失败。
        try {
            // 调用通道投递。
            result = sender.send(message);
        } catch (RuntimeException e) {
            // 通道抛错记为发送失败。
            result = ArchiveDeliveryResult.failed(ERR_SENDER);
        }
        // 通道接受则记成功。
        if (result.accepted()) {
            // 落到成功。
            return requireSaved(save(claimed, ArchiveStatus.SUCCESS, attempts, null));
        }
        // 次数用尽则终止，否则记失败待重试。
        ArchiveStatus target = attempts >= maxAttempts ? ArchiveStatus.DEAD : ArchiveStatus.FAILED;
        // 按目标状态落库。
        return requireSaved(save(claimed, target, attempts, result.errorCode()));
    }

    /**
     * 补偿：DEAD → PENDING（重置投递次数）。FAILED 仅 force 时可拉回；PENDING 无需补偿原样返回；SUCCESS 永不补偿。
     * 调用方须先确认身份门禁仍然放行。
     */
    public ReportArchiveOutboxRow compensate(String reportId, String outboxId, boolean force) {
        // 读取指定 Outbox。
        ReportArchiveOutboxRow row = require(outboxId);
        // 任务对不上则拒绝。
        if (!row.reportId().equals(reportId)) {
            // 抛出不属于该任务。
            throw new BusinessException(ErrorCode.PARAM_INVALID, "档案 Outbox 不属于该任务");
        }
        // 读出当前状态。
        ArchiveStatus current = ArchiveStatus.valueOf(row.status());
        // 按状态决定能否拉回待投递。
        switch (current) {
            // 已成功则拒绝补偿。
            case SUCCESS -> throw new BusinessException(ErrorCode.PARAM_INVALID, "档案已成功，无需补偿");
            // 仍待投递则不改状态。
            case PENDING -> {
                // 原样返回。
                return row;
            }
            // 失败时仅强制补偿可拉回。
            case FAILED -> {
                // 未强制则拒绝拉回。
                if (!force) {
                    // 抛出仍在重试。
                    throw new BusinessException(ErrorCode.PARAM_INVALID, "仍在重试中，需 force 才能补偿");
                }
            }
            // 终止状态允许拉回。
            case DEAD -> {
                // 允许
            }
            // 发送中拉回待投递。条件更新保证只有一个实例改成。
            case SENDING -> {
                // 允许
            }
            // 没写明的状态拒绝
            default -> throw new IllegalStateException("未处理的档案状态");
        }
        // 重置为待投递且次数归零。
        ReportArchiveOutboxRow saved = save(row, ArchiveStatus.PENDING, 0, row.lastErrorCode());
        // 没更新到说明别的实例已经改过。
        if (saved == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "档案状态已被其他实例更新");
        }
        return saved;
    }

    /** 按标识读取档案 Outbox，不存在则拒绝。 */
    public ReportArchiveOutboxRow require(String outboxId) {
        // 查不到则拒绝。
        return store.findById(outboxId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "档案 Outbox 不存在"));
    }

    /** 把待投递或失败改成发送中。已经是发送中则续租。没领到返回空。 */
    private ReportArchiveOutboxRow claim(ReportArchiveOutboxRow row, ArchiveStatus current) {
        // 这次领取写下的更新时间，完成时必须对得上。
        Instant leasedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        // 过期的发送中只续更新时间。
        if (current == ArchiveStatus.SENDING) {
            // 续租失败说明别的实例已经领走
            if (!store.renewSending(row.outboxId(), row.updatedAt(), leasedAt)) {
                return null;
            }
            return copy(row, row.status(), row.attemptCount(), row.lastErrorCode(), leasedAt);
        }
        // 条件更新成发送中，0 行表示别的实例已领走。
        boolean claimed = store.compareAndSetStatus(
                row.outboxId(), current.name(), ArchiveStatus.SENDING.name(),
                row.attemptCount(), row.lastErrorCode(), row.updatedAt(), leasedAt);
        // 没改到说明别的实例已经领走
        if (!claimed) {
            return null;
        }
        return copy(row, ArchiveStatus.SENDING.name(), row.attemptCount(), row.lastErrorCode(), leasedAt);
    }

    /** 投递写回失败说明租约已被别的实例接走。 */
    private static ReportArchiveOutboxRow requireSaved(ReportArchiveOutboxRow saved) {
        // 写回失败说明租约已被别的实例接走
        if (saved == null) {
            throw new IllegalStateException("档案状态在投递期间被其他实例改掉");
        }
        return saved;
    }

    /** 校验迁移合法后更新状态并返回新行。没更新到返回空。 */
    private ReportArchiveOutboxRow save(
            ReportArchiveOutboxRow row, ArchiveStatus target, int attempts, String lastErrorCode) {
        // 读出迁移前状态。
        ArchiveStatus from = ArchiveStatus.valueOf(row.status());
        // 不允许的迁移直接拒绝。
        if (!from.canTransitionTo(target)) {
            // 抛出非法迁移。
            throw new IllegalStateException("非法档案状态迁移：" + from + " -> " + target);
        }
        // 仅当状态和这次租约的更新时间都没变时写回。
        Instant writtenAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        boolean updated = store.compareAndSetStatus(
                row.outboxId(), from.name(), target.name(), attempts, lastErrorCode, row.updatedAt(), writtenAt);
        // 没更新到说明租约已经变了
        if (!updated) {
            return null;
        }
        // 返回更新后的行。
        return copy(row, target.name(), attempts, lastErrorCode, writtenAt);
    }

    /** 复制一行并换上新的状态、次数和更新时间。 */
    private static ReportArchiveOutboxRow copy(
            ReportArchiveOutboxRow row, String status, int attemptCount, String lastErrorCode, Instant updatedAt) {
        return new ReportArchiveOutboxRow(
                row.outboxId(), row.reportId(), row.eventId(), row.schemaVersion(), status, attemptCount,
                lastErrorCode, row.payloadJson(), row.createdAt(), updatedAt);
    }
}
