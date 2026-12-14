package com.moonligh.report.controller;

import java.io.IOException;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.framework.Result;
import com.moonligh.consult.security.AccountIds;
import com.moonligh.report.api.res.CreateReportRes;
import com.moonligh.report.api.res.CriticalEventsRes;
import com.moonligh.report.api.res.ReportDetailRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.ReportParseService;
import com.moonligh.report.service.UploadedFile;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 报告上传、重解析、详情和危急事件查询。
 */
@RestController
@RequestMapping("/api/report/reports")
public class ReportController {

    private final ReportParseService reports;

    public ReportController(ReportParseService reports) {
        this.reports = reports;
    }

    /** 上传报告。同幂等键同内容回放。 */
    @PostMapping
    public Result<CreateReportRes> create(
            HttpServletRequest request,
            @RequestHeader(IdempotencyKeyFilter.HEADER) String idempotencyKey,
            @RequestParam("patientId") String patientId,
            @RequestParam(value = "reportType", required = false) String reportType,
            @RequestParam(value = "expectedPatientName", required = false) String expectedPatientName,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        // 取当前账号
        String accountId = AccountIds.of(request);
        // 创建并解析
        return Result.ok(reports.create(
                accountId, patientId, idempotencyKey, reportType, toUploaded(file), expectedPatientName));
    }

    /** 按报告标识重新解析。 */
    @PostMapping("/{reportId}/reparse")
    public Result<CreateReportRes> reparse(
            HttpServletRequest request,
            @RequestHeader(IdempotencyKeyFilter.HEADER) String idempotencyKey,
            @PathVariable String reportId) {
        // 取当前账号
        String accountId = AccountIds.of(request);
        // 重跑解析
        return Result.ok(reports.reparse(accountId, reportId, idempotencyKey));
    }

    /** 查报告详情。有阻断码时仍返回详情。 */
    @GetMapping("/{reportId}")
    public Result<ReportDetailRes> get(HttpServletRequest request, @PathVariable String reportId) {
        // 取当前账号并查详情
        String accountId = AccountIds.of(request);
        ReportDetailRes detail = reports.get(accountId, reportId);
        // 没有阻断就按成功返回
        if (detail.blockCode() == null) {
            return Result.ok(detail);
        }
        // 阻断码改成平台错误，详情仍放在 data
        ErrorCode code = errorCodeOf(detail.blockCode());
        return new Result<>(code.getCode(), code.getMessage(), detail);
    }

    /** 查这份报告的危急事件。 */
    @GetMapping("/{reportId}/critical-events")
    public Result<CriticalEventsRes> criticalEvents(HttpServletRequest request, @PathVariable String reportId) {
        // 取当前账号后查询
        String accountId = AccountIds.of(request);
        return Result.ok(reports.criticalEvents(accountId, reportId));
    }

    /** 把阻断数字对上平台错误码。 */
    private static ErrorCode errorCodeOf(int code) {
        // 按码值找枚举
        for (ErrorCode c : ErrorCode.values()) {
            // 码值相同就用这个
            if (c.getCode() == code) {
                return c;
            }
        }
        // 对不上就失败
        throw new IllegalStateException("未知平台错误码：" + code);
    }

    /** 把上传文件读成字节。没传文件则空。 */
    private static UploadedFile toUploaded(MultipartFile file) {
        // 没传文件
        if (file == null) {
            return null;
        }
        // 读出文件名、类型和字节
        try {
            return new UploadedFile(file.getOriginalFilename(), file.getContentType(), file.getBytes());
        } catch (IOException e) {
            // 读失败按参数错误
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件读取失败");
        }
    }
}
