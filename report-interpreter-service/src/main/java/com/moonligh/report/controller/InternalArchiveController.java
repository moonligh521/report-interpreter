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
import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.service.ArchiveOutboxService;

/**
 * 内部接口：按标识查档案，并派发到期档案。
 */
@RestController
@RequestMapping("/internal/report/archive")
public class InternalArchiveController {

    private final ArchiveOutboxService archive;

    public InternalArchiveController(ArchiveOutboxService archive) {
        this.archive = archive;
    }

    /** 按标识查一条档案 Outbox。 */
    @GetMapping("/outbox/{id}")
    public Result<ArchiveOutboxRes> get(@PathVariable String id) {
        // 交给档案服务查询
        return Result.ok(archive.getOutbox(id));
    }

    /** 按上限派发到期档案。 */
    @PostMapping("/outbox/dispatch-due")
    public Result<ArchiveDispatchDueRes> dispatchDue(@RequestBody(required = false) ArchiveDispatchDueReq req) {
        // 空请求按派发上限截断
        int limit = clampLimit(req == null ? null : req.limit());
        // 派发这一批并转成响应
        List<ArchiveDispatchDueItemRes> items = archive.dispatchDue(limit).stream()
                .map(InternalArchiveController::toRes)
                .toList();
        return Result.ok(new ArchiveDispatchDueRes(items));
    }

    /** 把条数收到派发上限以内。 */
    static int clampLimit(Integer limit) {
        // 没传条数就用派发上限
        return DispatchBatch.clamp(limit == null ? DispatchBatch.MAX : limit);
    }

    /** 档案行转成派发结果。 */
    static ArchiveDispatchDueItemRes toRes(ReportArchiveOutboxRow row) {
        // 只带标识、报告、状态和次数
        return new ArchiveDispatchDueItemRes(row.outboxId(), row.reportId(), row.status(), row.attemptCount());
    }
}
