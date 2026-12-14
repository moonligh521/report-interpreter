package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.framework.Result;
import com.moonligh.consult.security.AccountIds;
import com.moonligh.report.api.req.TriggerInterpretationReq;
import com.moonligh.report.api.res.InterpretationRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.ReportInterpretationService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 触发解读，并查询最近一次解读。
 */
@RestController
@RequestMapping("/api/report/reports")
public class InterpretationController {

    private final ReportInterpretationService interpretations;

    public InterpretationController(ReportInterpretationService interpretations) {
        this.interpretations = interpretations;
    }

    /** 按幂等键触发一次解读。 */
    @PostMapping("/{reportId}/interpretation")
    public Result<InterpretationRes> trigger(
            HttpServletRequest request,
            @RequestHeader(IdempotencyKeyFilter.HEADER) String idempotencyKey,
            @PathVariable String reportId,
            @RequestBody(required = false) TriggerInterpretationReq body) {
        // 取当前账号后触发
        String accountId = AccountIds.of(request);
        return toResult(interpretations.trigger(accountId, reportId, idempotencyKey, body));
    }

    /** 查最近一次解读。 */
    @GetMapping("/{reportId}/interpretation")
    public Result<InterpretationRes> get(HttpServletRequest request, @PathVariable String reportId) {
        // 取当前账号后查询
        String accountId = AccountIds.of(request);
        return toResult(interpretations.latest(accountId, reportId));
    }

    /** 没有阻断码就成功，否则改成平台错误并带上数据。 */
    private static Result<InterpretationRes> toResult(ReportInterpretationService.InterpretationView view) {
        // 没有阻断码
        if (view.code() == null) {
            return Result.ok(view.data());
        }
        // 阻断码改成平台错误
        ErrorCode code = errorCodeOf(view.code());
        return new Result<>(code.getCode(), code.getMessage(), view.data());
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
}
