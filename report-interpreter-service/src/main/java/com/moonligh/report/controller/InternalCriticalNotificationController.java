package com.moonligh.report.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.CriticalCompensateReq;
import com.moonligh.report.api.req.CriticalDispatchDueReq;
import com.moonligh.report.api.res.CriticalDispatchDueRes;
import com.moonligh.report.api.res.CriticalNotificationOutboxRes;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.service.CriticalNotificationService;

/**
 * 内部接口：危急通知批量派发与补偿。鉴权由 /internal/** 内部令牌过滤器负责。
 */
@RestController
@RequestMapping("/internal/report/critical/notifications")
public class InternalCriticalNotificationController {

    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 200;

    private final CriticalNotificationService notifications;

    public InternalCriticalNotificationController(CriticalNotificationService notifications) {
        this.notifications = notifications;
    }

    @PostMapping("/dispatch-due")
    public Result<CriticalDispatchDueRes> dispatchDue(@RequestBody(required = false) CriticalDispatchDueReq req) {
        int limit = clampLimit(req == null ? null : req.limit());
        List<CriticalNotificationOutboxRes> items = notifications.dispatchDue(Instant.now(), limit).stream()
                .map(InternalCriticalNotificationController::toRes)
                .toList();
        return Result.ok(new CriticalDispatchDueRes(items));
    }

    @PostMapping("/{outboxId}/compensate")
    public Result<CriticalNotificationOutboxRes> compensate(
            @PathVariable String outboxId, @RequestBody CriticalCompensateReq req) {
        boolean force = req != null && req.force();
        return Result.ok(toRes(notifications.compensate(outboxId, force)));
    }

    static int clampLimit(Integer limit) {
        int raw = limit == null ? DEFAULT_LIMIT : limit;
        return Math.min(MAX_LIMIT, Math.max(1, raw));
    }

    static CriticalNotificationOutboxRes toRes(CriticalNotificationOutboxRow row) {
        return new CriticalNotificationOutboxRes(
                row.outboxId(),
                row.eventId(),
                row.notificationStatus(),
                row.deliveryChannel(),
                row.attemptCount(),
                row.escalationPolicyVersion(),
                row.lastErrorCode());
    }
}
