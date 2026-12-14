package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.CorrectionReq;
import com.moonligh.report.api.res.CorrectionRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.ReportCorrectionService;

/** 内部接口：修订普通字段，不处理危急复核。 */
@RestController
@RequestMapping("/internal/report/corrections")
public class InternalCorrectionController {

    private final ReportCorrectionService corrections;

    public InternalCorrectionController(ReportCorrectionService corrections) {
        this.corrections = corrections;
    }

    /** 提交一条修订。同幂等键同内容回放。 */
    @PostMapping
    public Result<CorrectionRes> correct(
            @RequestHeader(value = IdempotencyKeyFilter.HEADER, required = false) String idempotencyKey,
            @RequestBody CorrectionReq req) {
        // 交给修订服务写入
        return Result.ok(corrections.correct(req, idempotencyKey));
    }
}
