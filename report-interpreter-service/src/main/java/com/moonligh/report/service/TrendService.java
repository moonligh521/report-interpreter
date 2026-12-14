package com.moonligh.report.service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.TrendPoint;
import com.moonligh.report.api.res.TrendRes;
import com.moonligh.report.domain.trend.TrendComparability;
import com.moonligh.report.domain.trend.TrendDisclaimer;
import com.moonligh.report.infrastructure.persistence.ReportTrendMapper;
import com.moonligh.report.infrastructure.persistence.TrendPointRow;

/**
 * 历史趋势查询：可比性判定 + 固定免责声明；不做病因/诊断推断。
 */
@Service
public class TrendService {

    private final ReportTrendMapper trends;

    public TrendService(ReportTrendMapper trends) {
        this.trends = trends;
    }

    /** 查一段时间内某指标的趋势。 */
    @Transactional(readOnly = true)
    public TrendRes trend(
            String accountId, String patientId, String canonicalCode, String specimenType,
            Instant from, Instant to, boolean requireComparable) {
        // 患者编号不能空
        if (!StringUtils.hasText(patientId)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "patientId 不能为空");
        }
        // 指标码不能空
        if (!StringUtils.hasText(canonicalCode)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "canonicalCode 不能为空");
        }
        // 指标码转成大写
        String code = canonicalCode.strip().toUpperCase(Locale.ROOT);
        // 标本类型去空白，没有则空
        String specimen = StringUtils.hasText(specimenType) ? specimenType.strip() : null;
        // 按账号和时间窗取点
        List<TrendPointRow> rows = trends.listTrendPoints(accountId, patientId, code, specimen, from, to);
        // 判断这些点能不能比
        TrendComparability.Decision decision = TrendComparability.evaluate(rows);
        // 转成对外的趋势点
        List<TrendPoint> points = rows.stream()
                .map(r -> new TrendPoint(
                        r.reportId(), r.specimenTime(), r.normalizedValue(), r.normalizedUnit(), r.parseVersion()))
                .toList();
        // 要求可比但实际不可比时不返回点
        if (requireComparable && !decision.comparable()) {
            return new TrendRes(code, false, decision.reason(), List.of(), TrendDisclaimer.TEXT);
        }
        // 返回可比结论和点
        return new TrendRes(code, decision.comparable(), decision.reason(), points, TrendDisclaimer.TEXT);
    }
}
