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
import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.service.CriticalNotificationService;

/**
 * 内部接口：派发到期危急通知，并补偿一条通知。
 */
@RestController
@RequestMapping("/internal/report/critical/notifications")
public class InternalCriticalNotificationController {

    private final CriticalNotificationService notifications;

    public InternalCriticalNotificationController(CriticalNotificationService notifications) {
        this.notifications = notifications;
    }

    /** 按上限派发到期危急通知。 */
    @PostMapping("/dispatch-due")
    public Result<CriticalDispatchDueRes> dispatchDue(@RequestBody(required = false) CriticalDispatchDueReq req) {
        // 空请求按派发上限截断
        int limit = clampLimit(req == null ? null : req.limit());
        // 派发这一批并转成响应
        List<CriticalNotificationOutboxRes> items = notifications.dispatchDue(Instant.now(), limit).stream()
                .map(InternalCriticalNotificationController::toRes)
                .toList();
        return Result.ok(new CriticalDispatchDueRes(items));
    }

    /** 补偿一条危急通知。 */
    @PostMapping("/{outboxId}/compensate")
    public Result<CriticalNotificationOutboxRes> compensate(
            @PathVariable String outboxId, @RequestBody CriticalCompensateReq req) {
        // 请求可以要求强制重发
        boolean force = req != null && req.force();
        // 交给通知服务补偿
        return Result.ok(toRes(notifications.compensate(outboxId, force)));
    }

    /** 把条数收到派发上限以内。 */
    static int clampLimit(Integer limit) {
        // 没传条数就用派发上限
        return DispatchBatch.clamp(limit == null ? DispatchBatch.MAX : limit);
    }

    /** 通知行转成派发结果。 */
    static CriticalNotificationOutboxRes toRes(CriticalNotificationOutboxRow row) {
        // 带上标识、状态、通道、次数和上次错误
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
