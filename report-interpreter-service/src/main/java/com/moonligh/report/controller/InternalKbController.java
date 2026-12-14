package com.moonligh.report.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.KbPublishReq;
import com.moonligh.report.api.req.KbReseedReq;
import com.moonligh.report.api.req.KbRetireReq;
import com.moonligh.report.api.res.KbReleaseRes;
import com.moonligh.report.api.res.KbReseedRes;
import com.moonligh.report.infrastructure.persistence.KbReviewEventRow;
import com.moonligh.report.service.KbAdminService;
import com.moonligh.report.service.KbReleaseService;

/**
 * 内部接口：知识库灌数、发布、停用和复核记录。
 */
@RestController
@RequestMapping("/internal/report/kb")
public class InternalKbController {

    private final KbAdminService kbAdmin;
    private final KbReleaseService kbRelease;

    public InternalKbController(KbAdminService kbAdmin, KbReleaseService kbRelease) {
        this.kbAdmin = kbAdmin;
        this.kbRelease = kbRelease;
    }

    /** 按请求重新灌入知识。 */
    @PostMapping("/reseed")
    public Result<KbReseedRes> reseed(@RequestBody(required = false) KbReseedReq req) {
        // 交给知识管理灌数
        return Result.ok(kbAdmin.reseed(req));
    }

    /** 发布一篇知识文档。 */
    @PostMapping("/documents/{docId}/publish")
    public Result<KbReleaseRes> publish(@PathVariable String docId, @RequestBody KbPublishReq req) {
        // 交给发布服务
        return Result.ok(kbRelease.publish(docId, req));
    }

    /** 停用一篇知识文档。 */
    @PostMapping("/documents/{docId}/retire")
    public Result<KbReleaseRes> retire(@PathVariable String docId, @RequestBody KbRetireReq req) {
        // 交给发布服务停用
        return Result.ok(kbRelease.retire(docId, req));
    }

    /** 查一篇文档的复核记录。 */
    @GetMapping("/documents/{docId}/review-events")
    public Result<List<KbReviewEventRow>> reviewEvents(@PathVariable String docId) {
        // 按文档标识列出记录
        return Result.ok(kbRelease.listEvents(docId));
    }
}
