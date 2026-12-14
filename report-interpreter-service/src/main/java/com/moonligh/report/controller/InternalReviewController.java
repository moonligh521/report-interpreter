package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.Result;
import com.moonligh.report.api.req.CreateReviewReq;
import com.moonligh.report.api.req.ResolveReviewReq;
import com.moonligh.report.api.res.CreateReviewRes;
import com.moonligh.report.api.res.ResolveReviewRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.ReviewService;

/**
 * 内部接口：创建和结案人工复核。
 */
@RestController
@RequestMapping("/internal/report/reviews")
public class InternalReviewController {

    private final ReviewService reviews;

    public InternalReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    /** 创建一条复核。同幂等键同内容回放。 */
    @PostMapping
    public Result<CreateReviewRes> create(
            @RequestHeader(value = IdempotencyKeyFilter.HEADER, required = false) String idempotencyKey,
            @RequestBody CreateReviewReq req) {
        // 交给复核服务创建
        return Result.ok(reviews.create(req, idempotencyKey));
    }

    /** 结案一条复核。同幂等键同内容回放。 */
    @PostMapping("/{id}/resolve")
    public Result<ResolveReviewRes> resolve(
            @PathVariable("id") String reviewTaskId,
            @RequestHeader(value = IdempotencyKeyFilter.HEADER, required = false) String idempotencyKey,
            @RequestBody ResolveReviewReq req) {
        // 交给复核服务结案
        return Result.ok(reviews.resolve(reviewTaskId, req, idempotencyKey));
    }
}
