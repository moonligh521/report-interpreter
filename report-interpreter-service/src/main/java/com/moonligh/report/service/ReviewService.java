package com.moonligh.report.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.CreateReviewReq;
import com.moonligh.report.api.req.ResolveReviewReq;
import com.moonligh.report.api.res.CreateReviewRes;
import com.moonligh.report.api.res.ResolveReviewRes;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.critical.NotificationStatus;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.review.ReviewTaskStore;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportReviewTaskMapper;
import com.moonligh.report.infrastructure.persistence.ReportReviewTaskRow;
import com.moonligh.consult.framework.Ids;

/**
 * 人工复核任务。创建与结案（resolve）属于危急/覆盖复核通道，与普通字段修订分离（M-R6）。
 */
@Service
public class ReviewService {

    static final String STATUS_OPEN = "OPEN";
    static final String STATUS_RESOLVED = "RESOLVED";
    private static final Set<String> PRIORITIES = Set.of("NORMAL", "HIGH", "URGENT");
    private static final int MAX_KEY = 64;
    private static final int MAX_REASON = 512;

    private final ReviewTaskStore tasks;
    private final ReportReviewTaskMapper reviewMapper;
    private final ReportJobStore jobs;
    private final CriticalEventStore criticalEvents;
    private final CriticalNotificationManager notifications;

    public ReviewService(
            ReviewTaskStore tasks, ReportReviewTaskMapper reviewMapper, ReportJobStore jobs,
            CriticalEventStore criticalEvents, CriticalNotificationManager notifications) {
        this.tasks = tasks;
        this.reviewMapper = reviewMapper;
        this.jobs = jobs;
        this.criticalEvents = criticalEvents;
        this.notifications = notifications;
    }

    /** 创建复核任务。同幂等键同内容回放。 */
    @Transactional
    public CreateReviewRes create(CreateReviewReq req, String idempotencyKey) {
        // 校验键、原因和优先级
        validate(req, idempotencyKey);
        // 优先级转成大写
        String priority = req.priority().strip().toUpperCase(java.util.Locale.ROOT);
        // 原因去掉首尾空白
        String reason = req.reason().strip();
        // 按幂等键查已有任务
        Optional<ReportReviewTaskRow> existing = tasks.findByIdempotency(idempotencyKey);
        // 已有则回放或冲突
        if (existing.isPresent()) {
            return replay(existing.get(), req.reportId(), reason, priority);
        }
        // 报告必须存在
        jobs.findById(req.reportId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 组装待处理复核
        ReportReviewTaskRow row = new ReportReviewTaskRow(
                "rvw_" + Ids.newCompact(),
                req.reportId(), reason, priority, STATUS_OPEN, idempotencyKey, null, null, null, null);
        // 写入复核任务
        try {
            tasks.insert(row);
        } catch (DuplicateKeyException e) {
            // 并发同键则回放或冲突
            return replay(
                    tasks.findByIdempotency(idempotencyKey).orElseThrow(() -> e), req.reportId(), reason, priority);
        }
        // 返回任务编号和状态
        return new CreateReviewRes(row.reviewTaskId(), row.status());
    }

    /**
     * 结案危急/覆盖复核：标记 RESOLVED，并将该报告 PENDING_REVIEW 通知放行为 PENDING。
     * 不产生新 parseVersion（普通修订走 /internal/report/corrections）。
     */
    @Transactional
    public ResolveReviewRes resolve(String reviewTaskId, ResolveReviewReq req, String idempotencyKey) {
        // 幂等键缺失或超长
        if (!StringUtils.hasText(idempotencyKey) || idempotencyKey.length() > MAX_KEY) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "缺少或非法 Idempotency-Key");
        }
        // 结案结论不能空
        if (req == null || !StringUtils.hasText(req.resolution())) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "resolution 不能为空");
        }
        // 结案结论和说明去掉空白
        String resolution = req.resolution().strip();
        String note = req.note() == null ? "" : req.note().strip();
        // 取出复核任务
        ReportReviewTaskRow row = reviewMapper.findById(reviewTaskId);
        // 任务不存在
        if (row == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "复核任务不存在");
        }
        // 已经结案则按结案幂等键回放或冲突
        if (STATUS_RESOLVED.equals(row.status())) {
            return replayResolve(row, idempotencyKey, resolution, note);
        }
        // 仅当状态仍是读到的值时写下结案内容
        if (reviewMapper.resolve(reviewTaskId, row.status(), STATUS_RESOLVED, resolution, note, idempotencyKey) == 0) {
            // 并发结案后再读一次
            ReportReviewTaskRow again = reviewMapper.findById(reviewTaskId);
            // 并发已经结案则按内容回放
            if (again != null && STATUS_RESOLVED.equals(again.status())) {
                return replayResolve(again, idempotencyKey, resolution, note);
            }
            throw new BusinessException(ErrorCode.PARAM_INVALID, "复核状态已被其他实例更新");
        }
        // 逐条危急事件看通知
        for (var event : criticalEvents.listEventsByReport(row.reportId())) {
            // 查这条事件的通知
            Optional<CriticalNotificationOutboxRow> outbox = criticalEvents.findOutboxByEvent(event.eventId());
            // 待复核的才放行
            if (outbox.isPresent()
                    && NotificationStatus.PENDING_REVIEW.name().equals(outbox.get().notificationStatus())) {
                // 放行这条通知
                notifications.releaseAfterReview(outbox.get().outboxId());
            }
        }
        // 返回已结案
        return new ResolveReviewRes(reviewTaskId, STATUS_RESOLVED);
    }

    /** 已结案时按结案幂等键和内容回放。不一致则冲突。 */
    private static ResolveReviewRes replayResolve(
            ReportReviewTaskRow row, String idempotencyKey, String resolution, String note) {
        // 库里的说明没有则按空串比
        String storedNote = row.note() == null ? "" : row.note();
        // 键、结论和说明都要一致
        boolean same = idempotencyKey.equals(row.resolveIdempotencyKey())
                && resolution.equals(row.resolution())
                && note.equals(storedNote);
        // 内容不一致
        if (!same) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "同一 Idempotency-Key 的结案内容不一致");
        }
        return new ResolveReviewRes(row.reviewTaskId(), STATUS_RESOLVED);
    }

    /** 同键回放。内容不一致则冲突。 */
    private static CreateReviewRes replay(ReportReviewTaskRow row, String reportId, String reason, String priority) {
        // 报告、原因和优先级都要一致
        boolean same = row.reportId().equals(reportId) && row.reason().equals(reason) && row.priority().equals(priority);
        // 内容不一致
        if (!same) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "同一 Idempotency-Key 的请求内容不一致");
        }
        // 按已入库任务回放
        return new CreateReviewRes(row.reviewTaskId(), row.status());
    }

    /** 校验幂等键、报告、原因和优先级。 */
    private static void validate(CreateReviewReq req, String key) {
        // 幂等键缺失或超长
        if (!StringUtils.hasText(key) || key.length() > MAX_KEY) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "缺少或非法 Idempotency-Key");
        }
        // 报告编号不能空
        if (req == null || !StringUtils.hasText(req.reportId())) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reportId 不能为空");
        }
        // 原因不能空且不超过 512 字
        if (!StringUtils.hasText(req.reason()) || req.reason().strip().length() > MAX_REASON) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "reason 不能为空且不超过 512 字");
        }
        // 优先级只允许三档
        if (!StringUtils.hasText(req.priority())
                || !PRIORITIES.contains(req.priority().strip().toUpperCase(java.util.Locale.ROOT))) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "priority 仅支持 NORMAL / HIGH / URGENT");
        }
    }
}
