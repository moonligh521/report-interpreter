package com.moonligh.report.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.ArchiveDispatchDueReq;
import com.moonligh.report.api.res.ArchiveDispatchDueItemRes;
import com.moonligh.report.api.res.ArchiveDispatchDueRes;
import com.moonligh.report.api.res.ArchiveOutboxRes;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.service.ArchiveOutboxService;

/**
 * 内部接口：档案 Outbox 查询与到期派发。鉴权由 /internal/** 内部令牌过滤器负责。
 */
@RestController
@RequestMapping("/internal/report/archive")
public class InternalArchiveController {

    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 200;

    private final ArchiveOutboxService archive;

    public InternalArchiveController(ArchiveOutboxService archive) {
        this.archive = archive;
    }

    @GetMapping("/outbox/{id}")
    public Result<ArchiveOutboxRes> get(@PathVariable String id) {
        return Result.ok(archive.getOutbox(id));
    }

    @PostMapping("/outbox/dispatch-due")
    public Result<ArchiveDispatchDueRes> dispatchDue(@RequestBody(required = false) ArchiveDispatchDueReq req) {
        int limit = clampLimit(req == null ? null : req.limit());
        List<ArchiveDispatchDueItemRes> items = archive.dispatchDue(limit).stream()
                .map(InternalArchiveController::toRes)
                .toList();
        return Result.ok(new ArchiveDispatchDueRes(items));
    }

    static int clampLimit(Integer limit) {
        int raw = limit == null ? DEFAULT_LIMIT : limit;
        return Math.min(MAX_LIMIT, Math.max(1, raw));
    }

    static ArchiveDispatchDueItemRes toRes(ReportArchiveOutboxRow row) {
        return new ArchiveDispatchDueItemRes(row.outboxId(), row.reportId(), row.status(), row.attemptCount());
    }
}
