package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.consult.security.AccountIds;
import com.moonligh.report.api.req.AckCriticalReq;
import com.moonligh.report.api.res.AckCriticalRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.CriticalAckService;

import jakarta.servlet.http.HttpServletRequest;

/** 患者确认一条危急通知。 */
@RestController
@RequestMapping("/api/report/reports")
public class CriticalAckController {

    private final CriticalAckService acks;

    public CriticalAckController(CriticalAckService acks) {
        this.acks = acks;
    }

    /** 按报告和事件标识确认。同幂等键同内容回放。 */
    @PostMapping("/{reportId}/critical-events/{eventId}/ack")
    public Result<AckCriticalRes> ack(
            HttpServletRequest request,
            @RequestHeader(IdempotencyKeyFilter.HEADER) String idempotencyKey,
            @PathVariable String reportId,
            @PathVariable String eventId,
            @RequestBody(required = false) AckCriticalReq body) {
        // 取当前账号
        String accountId = AccountIds.of(request);
        // 没传体就按空确认
        return Result.ok(acks.ack(accountId, reportId, eventId, body == null ? new AckCriticalReq(null) : body));
    }
}
