package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.CompensateReq;
import com.moonligh.report.api.res.CompensateRes;
import com.moonligh.report.service.ArchiveOutboxService;

/**
 * 内部接口：补偿一条档案 Outbox。
 */
@RestController
@RequestMapping("/internal/report/jobs")
public class InternalJobController {

    private final ArchiveOutboxService archive;

    public InternalJobController(ArchiveOutboxService archive) {
        this.archive = archive;
    }

    /** 按标识补偿。已在等待的原样返回，已成功的拒绝。 */
    @PostMapping("/{id}/compensate")
    public Result<CompensateRes> compensate(@PathVariable String id, @RequestBody CompensateReq req) {
        // 交给档案服务按幂等规则补偿
        return Result.ok(archive.compensate(id, req));
    }
}
