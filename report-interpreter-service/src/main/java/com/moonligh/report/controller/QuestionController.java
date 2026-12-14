package com.moonligh.report.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.consult.framework.Result;
import com.moonligh.consult.security.AccountIds;
import com.moonligh.report.api.req.AskQuestionReq;
import com.moonligh.report.api.res.AskQuestionRes;
import com.moonligh.consult.framework.IdempotencyKeyFilter;
import com.moonligh.report.service.ReportQuestionService;

import jakarta.servlet.http.HttpServletRequest;

/** 对一份报告追问。 */
@RestController
@RequestMapping("/api/report/reports")
public class QuestionController {

    private final ReportQuestionService questions;

    public QuestionController(ReportQuestionService questions) {
        this.questions = questions;
    }

    /** 提交一个问题。同幂等键同内容回放。 */
    @PostMapping("/{reportId}/questions")
    public Result<AskQuestionRes> ask(
            HttpServletRequest request,
            @RequestHeader(IdempotencyKeyFilter.HEADER) String idempotencyKey,
            @PathVariable String reportId,
            @RequestBody AskQuestionReq body) {
        // 取当前账号后追问
        String accountId = AccountIds.of(request);
        return toResult(questions.ask(accountId, reportId, idempotencyKey, body));
    }

    /** 没有阻断码就成功，否则改成平台错误并带上数据。 */
    private static Result<AskQuestionRes> toResult(ReportQuestionService.QuestionView view) {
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
