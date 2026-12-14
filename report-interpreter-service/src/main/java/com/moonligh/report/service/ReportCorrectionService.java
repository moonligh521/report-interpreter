package com.moonligh.report.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.CorrectionPatch;
import com.moonligh.report.api.req.CorrectionReq;
import com.moonligh.report.api.res.CorrectionRes;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ReportParseStore;
import com.moonligh.report.domain.parse.ReportType;
import com.moonligh.report.domain.rule.IdentifiedIndicator;
import com.moonligh.report.domain.rule.PatientFactsResolution;
import com.moonligh.report.infrastructure.persistence.ReportCorrectionMapper;
import com.moonligh.report.infrastructure.persistence.ReportCorrectionRow;
import com.moonligh.report.infrastructure.persistence.ReportIndicatorRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;
import com.moonligh.report.infrastructure.persistence.ReportSourceEvidenceRow;
import com.moonligh.consult.framework.Ids;

/**
 * 普通字段修订：新 parseVersion + 重跑规则（M-R5）。与危急复核接口分离（M-R6）。
 */
@Service
public class ReportCorrectionService {

    private final ReportJobStore jobs;
    private final ReportParseStore parses;
    private final ReportRuleService rules;
    private final ReportCorrectionMapper corrections;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    public ReportCorrectionService(
            ReportJobStore jobs, ReportParseStore parses, ReportRuleService rules, ReportCorrectionMapper corrections,
            PlatformTransactionManager transactionManager) {
        this.jobs = jobs;
        this.parses = parses;
        this.rules = rules;
        this.corrections = corrections;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 修订指标并生成新解析版本。同幂等键回放。人口学不在事务里。 */
    public CorrectionRes correct(CorrectionReq req, String idempotencyKey) {
        // 幂等键缺失或超长
        if (!StringUtils.hasText(idempotencyKey) || idempotencyKey.length() > 64) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "缺少或非法 Idempotency-Key");
        }
        // 报告和审核人不能空
        if (req == null || !StringUtils.hasText(req.reportId()) || !StringUtils.hasText(req.reviewerId())) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "reportId/reviewerId 不能为空");
        }
        // 修订项不能空
        if (req.patches() == null || req.patches().isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "patches 不能为空");
        }
        // 按幂等键查已有修订
        Optional<ReportCorrectionRow> existing = Optional.ofNullable(corrections.findByIdempotency(idempotencyKey));
        // 已有则回放或冲突
        if (existing.isPresent()) {
            return replay(existing.get(), req);
        }

        // 先读就诊人，人口学放在事务外
        ReportJobRow preview = jobs.findById(req.reportId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        PatientFactsResolution facts = rules.previewFacts(preview.patientId());
        // 修订行和规则放在同一个事务里
        return transactionTemplate.execute(status -> writeCorrection(req, idempotencyKey, facts));
    }

    /** 写入新解析、规则和修订记录。人口学已经取到。 */
    private CorrectionRes writeCorrection(CorrectionReq req, String idempotencyKey, PatientFactsResolution facts) {
        // 锁住报告
        ReportJobRow job = jobs.lockById(req.reportId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 取当前生效解析
        ReportParseResultRow base = parses.findActive(req.reportId())
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "报告尚无解析结果"));
        // 基线版本必须是当前生效版
        if (base.parseVersion() != req.parseVersionBase()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "parseVersionBase 与当前 active 版本不一致");
        }

        // 逐条检查修订字段
        for (CorrectionPatch p : req.patches()) {
            // 编号、数值或原因缺失
            if (!StringUtils.hasText(p.indicatorId()) || p.normalizedValue() == null || !StringUtils.hasText(p.reason())) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "patch 字段不完整");
            }
        }

        // 取出旧指标
        List<ReportIndicatorRow> oldIndicators = parses.listIndicators(base.id());
        // 修订的指标必须存在
        for (CorrectionPatch p : req.patches()) {
            // 对不上旧指标
            if (oldIndicators.stream().noneMatch(r -> r.id().equals(p.indicatorId()))) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "指标不存在: " + p.indicatorId());
            }
        }

        // 新版本号
        int newVersion = parses.maxVersion(req.reportId()) + 1;
        // 关掉旧的生效版本
        parses.deactivatePrevious(req.reportId());
        // 生成新解析编号
        String parseId = "prs_" + Ids.newCompact();
        // 写入新的生效解析
        parses.insertParseResult(new ReportParseResultRow(
                parseId, req.reportId(), newVersion, true, base.reportType(), base.parseConfidence(),
                ReportParseService.STATUS_PARSED, idempotencyKey, base.structureJson(), base.specimenTime()));

        // 准备新指标行
        List<ReportIndicatorRow> newRows = new ArrayList<>();
        // 准备交给规则的指标
        List<IdentifiedIndicator> identified = new ArrayList<>();
        // 准备解析指标
        List<ParsedIndicator> parsed = new ArrayList<>();
        // 逐条复制并套用修订
        for (ReportIndicatorRow old : oldIndicators) {
            // 有修订就换值
            BigDecimal value = patchedValue(req.patches(), old);
            // 生成新指标编号
            String newId = "ind_" + Ids.newCompact();
            // 组装新指标行
            ReportIndicatorRow row = new ReportIndicatorRow(
                    newId, parseId, req.reportId(), newVersion,
                    old.rawName(), old.rawValue(), old.rawUnit(), old.canonicalCode(), old.specimenType(),
                    value, old.normalizedUnit(), old.normalizationStatus(), old.refLow(), old.refHigh(),
                    old.confOcr(), old.confStructure(), old.confExtraction(), old.confNormalization(),
                    old.confName(), old.confValue(), old.confUnit(), old.confRefRange(),
                    old.subReportId(), old.reportTime());
            // 收进待写入列表
            newRows.add(row);
            // 沿用旧证据，没有则用原文拼一条
            SourceEvidence evidence = parses.findEvidence(old.id())
                    .map(e -> new SourceEvidence(e.pageIndex(), e.rawText(), null))
                    .orElse(new SourceEvidence(0, old.rawName() + " " + old.rawValue(), null));
            // 组装解析指标
            ParsedIndicator ind = new ParsedIndicator(
                    old.rawName(), old.rawValue(), old.rawUnit(), old.canonicalCode(), old.specimenType(),
                    value, old.normalizedUnit(), old.normalizationStatus(), old.refLow(), old.refHigh(),
                    new FieldConfidence(
                            old.confOcr(), old.confStructure(), old.confExtraction(), old.confNormalization(),
                            old.confName(), old.confValue(), old.confUnit(), old.confRefRange()),
                    evidence, old.subReportId(), old.reportTime());
            // 收进解析结果
            parsed.add(ind);
            // 收进规则输入
            identified.add(new IdentifiedIndicator(newId, ind));
            // 写入新证据
            parses.insertEvidence(new ReportSourceEvidenceRow(
                    "evd_" + Ids.newCompact(),
                    newId, evidence.pageIndex(), evidence.rawText(), null));
        }
        // 写入新指标
        parses.insertIndicators(newRows);

        // 还原报告类型
        ReportType type = ReportType.valueOf(base.reportType());
        // 组装解析结果
        ParseResult result = new ParseResult(
                type, parsed, base.parseConfidence(), null, StructureJson.toDomain(StructureJson.read(base.structureJson())));
        // 用已经取到的人口学写规则
        rules.apply(req.reportId(), newVersion, result, identified, job.expectedPatientName(), facts);

        // 组装修订记录
        ReportCorrectionRow row = new ReportCorrectionRow(
                "cor_" + Ids.newCompact(), req.reportId(), req.parseVersionBase(),
                newVersion, req.reviewerId().strip(), writePatches(req.patches()), idempotencyKey, null);
        // 写入修订
        try {
            corrections.insert(row);
        } catch (DuplicateKeyException e) {
            // 并发同键则回放或冲突
            return replay(corrections.findByIdempotency(idempotencyKey), req);
        }
        // 返回新版本
        return new CorrectionRes(newVersion, true);
    }

    /** 同键回放。内容不一致则冲突。 */
    private static CorrectionRes replay(ReportCorrectionRow row, CorrectionReq req) {
        // 报告、基线版本、审核人和修订项要一致
        boolean same = row.reportId().equals(req.reportId())
                && row.parseVersionBase() == req.parseVersionBase()
                && row.reviewerId().equals(req.reviewerId().strip());
        // 内容不一致
        if (!same) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "同一 Idempotency-Key 的请求内容不一致");
        }
        // 按已入库版本回放
        return new CorrectionRes(row.newParseVersion(), true);
    }

    /** 找到这条指标的修订值，没有则沿用旧值。 */
    private static BigDecimal patchedValue(List<CorrectionPatch> patches, ReportIndicatorRow old) {
        // 按指标编号找修订
        for (CorrectionPatch p : patches) {
            // 命中则用新值
            if (old.id().equals(p.indicatorId())) {
                return p.normalizedValue();
            }
        }
        // 没有修订则沿用旧值
        return old.normalizedValue();
    }

    /** 把修订项写成 JSON。 */
    private String writePatches(List<CorrectionPatch> patches) {
        // 序列化
        try {
            return json.writeValueAsString(patches);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
    }
}
