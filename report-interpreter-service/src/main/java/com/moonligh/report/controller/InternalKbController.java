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

@RestController
@RequestMapping("/internal/report/kb")
public class InternalKbController {

    private final KbAdminService kbAdmin;
    private final KbReleaseService kbRelease;

    public InternalKbController(KbAdminService kbAdmin, KbReleaseService kbRelease) {
        this.kbAdmin = kbAdmin;
        this.kbRelease = kbRelease;
    }

    @PostMapping("/reseed")
    public Result<KbReseedRes> reseed(@RequestBody(required = false) KbReseedReq req) {
        return Result.ok(kbAdmin.reseed(req));
    }

    @PostMapping("/documents/{docId}/publish")
    public Result<KbReleaseRes> publish(@PathVariable String docId, @RequestBody KbPublishReq req) {
        return Result.ok(kbRelease.publish(docId, req));
    }

    @PostMapping("/documents/{docId}/retire")
    public Result<KbReleaseRes> retire(@PathVariable String docId, @RequestBody KbRetireReq req) {
        return Result.ok(kbRelease.retire(docId, req));
    }

    @GetMapping("/documents/{docId}/review-events")
    public Result<List<KbReviewEventRow>> reviewEvents(@PathVariable String docId) {
        return Result.ok(kbRelease.listEvents(docId));
    }
}
