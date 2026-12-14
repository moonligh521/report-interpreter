package com.moonligh.report.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.CreateReportRes;
import com.moonligh.report.api.res.CriticalEventsRes;
import com.moonligh.report.api.res.FieldConfidence;
import com.moonligh.report.api.res.IndicatorDto;
import com.moonligh.report.api.res.ReportDetailRes;
import com.moonligh.report.api.res.SourceEvidence;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.parse.DocumentQualityStatus;
import com.moonligh.report.domain.parse.ParseContext;
import com.moonligh.report.domain.parse.ParseQualityGate;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.parse.ParsedIndicator;
import com.moonligh.report.domain.parse.ParserRegistry;
import com.moonligh.report.domain.parse.ExtractedDocument;
import com.moonligh.report.domain.parse.ProbeReport;
import com.moonligh.report.domain.parse.QualityVerdict;
import com.moonligh.report.domain.parse.ReportParseStore;
import com.moonligh.report.domain.parse.ReportParser;
import com.moonligh.report.domain.parse.ReportType;
import com.moonligh.report.domain.parse.UploadGuard;
import com.moonligh.report.domain.rule.IdentifiedIndicator;
import com.moonligh.report.domain.rule.IdentityStatus;
import com.moonligh.report.domain.rule.PatientFactsResolution;
import com.moonligh.report.domain.rule.SafetyVerdict;
import com.moonligh.report.infrastructure.extraction.FakeDocumentExtractionAdapter;
import com.moonligh.report.infrastructure.parser.NativePdfParser;
import com.moonligh.report.infrastructure.parser.OcrLayoutParser;
import com.moonligh.report.infrastructure.persistence.ReportIndicatorRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;
import com.moonligh.report.infrastructure.persistence.ReportSourceEvidenceRow;
import com.moonligh.consult.framework.Ids;
import com.moonligh.consult.framework.Digests;

/**
 * 报告建单、上传校验、解析与版本化落库（仅 LAB_PANEL）。
 */
@Service
public class ReportParseService {

    static final String STATUS_CREATED = "CREATED";
    static final String STATUS_PARSED = "PARSED";
    static final String STATUS_NEED_MANUAL_REVIEW = "NEED_MANUAL_REVIEW";
    private static final String UNKNOWN_TYPE = "UNKNOWN";
    private static final int MAX_NAME_LENGTH = 128;

    private final ReportJobStore jobs;
    private final ReportParseStore parses;
    private final ParserRegistry registry;
    private final ReportProperties properties;
    private final ReportRuleService rules;
    private final IndicatorDtoAssembler assembler;
    private final ParseManifestRecorder manifests;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper json = new ObjectMapper();

    public ReportParseService(
            ReportJobStore jobs, ReportParseStore parses, ParserRegistry registry, ReportProperties properties,
            ReportRuleService rules, IndicatorDtoAssembler assembler, ParseManifestRecorder manifests,
            PlatformTransactionManager transactionManager) {
        this.assembler = assembler;
        this.jobs = jobs;
        this.parses = parses;
        this.registry = registry;
        this.properties = properties;
        this.rules = rules;
        this.manifests = manifests;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 建单并解析。同幂等键同内容回放。抽取和人口学不在事务里。 */
    public CreateReportRes create(
            String accountId, String patientId, String idempotencyKey, String reportType, UploadedFile file,
            String expectedPatientName) {
        // 患者编号不能空
        if (!StringUtils.hasText(patientId)) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "patientId 不能为空");
        }
        // 解析报告类型
        ReportType type = resolveType(reportType);
        // 校验上传文件
        UploadGuard.Kind kind = checkFile(file);
        // 整理期望姓名
        String expectedName = normalizeExpectedName(expectedPatientName);
        // 计算请求摘要
        String hash = requestHash(patientId, type, expectedName, file.content());

        // 按幂等键查已有任务
        Optional<ReportJobRow> existing = jobs.findByIdempotency(accountId, idempotencyKey);
        // 同键已存在则回放或冲突
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }
        // 生成报告编号
        String reportId = "rpt_" + Ids.newCompact();
        // 文本夹具保留原文
        String sourceText = kind == UploadGuard.Kind.TEXT_FIXTURE
                ? new String(file.content(), StandardCharsets.UTF_8)
                : null;
        // 组装新建任务。成功解析时和结果放在同一个事务里写入。
        ReportJobRow row = new ReportJobRow(
                reportId, accountId, patientId, idempotencyKey, STATUS_CREATED, 1L,
                type.name(), hash, sourceText, expectedName, null, null);
        // 组装解析上下文
        ParseContext ctx = new ParseContext(reportId, type, file.fileName(), file.contentType(), file.content());
        // 选择解析器
        Optional<ReportParser> parser = registry.find(ctx);
        // 没有解析器
        if (parser.isEmpty()) {
            // PDF/图片不得静默停在已创建
            if (kind == UploadGuard.Kind.PDF || kind == UploadGuard.Kind.IMAGE) {
                // 记下没有解析器。任务行不落库。
                manifests.recordFailureNewTx(manifests.row(
                        reportId, hash, failureManifestVersion(), "NONE", "0", "", "", "", 0, 0, 0,
                        DocumentQualityStatus.FAILED, List.of(), null, List.of(),
                        "ROUTE", "NO_PARSER"));
                // 拒绝本次解析
                throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "无可用解析器");
            }
            // 其余类型只写一条已创建任务
            try {
                transactionTemplate.executeWithoutResult(status -> jobs.insert(row));
            } catch (DuplicateKeyException e) {
                // 并发同键以先入库者为准
                return replay(jobs.findByIdempotency(accountId, idempotencyKey).orElseThrow(() -> e), hash);
            }
            return new CreateReportRes(reportId, STATUS_CREATED, 0);
        }
        // 执行解析。抽取在事务外，落库在一个事务里。
        try {
            ParseOutcome outcome = runParse(
                    reportId, ctx, parser.get(), null, expectedName, hash, patientId, row, false);
            return new CreateReportRes(reportId, outcome.status(), outcome.version());
        } catch (DuplicateKeyException e) {
            // 并发同键：以先入库者为准回放或冲突
            return replay(jobs.findByIdempotency(accountId, idempotencyKey).orElseThrow(() -> e), hash);
        }
    }

    /** 按原文重解析。同幂等键回放已有版本。抽取和人口学不在事务里。 */
    public CreateReportRes reparse(String accountId, String reportId, String idempotencyKey) {
        // 锁定并核对账号
        ReportJobRow job = jobs.lockById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 查同键是否已重解析
        Optional<ReportParseResultRow> replayed = parses.findByRequestKey(reportId, idempotencyKey);
        // 已有结果则按当前状态回放
        if (replayed.isPresent()) {
            return new CreateReportRes(reportId, job.status(), replayed.get().parseVersion());
        }
        // 还原报告类型
        ReportType type = resolveType(job.reportType());
        // 没有原文不能重解析
        if (!StringUtils.hasText(job.sourceText())) {
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "无可重解析的原文");
        }
        // 用原文组装解析上下文
        ParseContext ctx = new ParseContext(
                reportId, type, "reparse.lab.txt", "text/plain", job.sourceText().getBytes(StandardCharsets.UTF_8));
        // 取解析器，没有则失败
        ReportParser parser = registry.find(ctx)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "无可用解析器"));
        // 沿用原请求摘要
        String hash = job.requestHash() == null ? "reparse" : job.requestHash();
        // 抽取在事务外。升版本和落库在同一个事务里。
        ParseOutcome outcome = runParse(
                reportId, ctx, parser, idempotencyKey, job.expectedPatientName(), hash, job.patientId(), null, true);
        // 返回新版本
        return new CreateReportRes(reportId, outcome.status(), outcome.version());
    }

    /** 查报告详情。身份冲突时不返回指标。 */
    @Transactional(readOnly = true)
    public ReportDetailRes get(String accountId, String reportId) {
        // 核对账号后取任务
        ReportJobRow job = jobs.findById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 没有类型记为未知
        String jobType = job.reportType() == null ? UNKNOWN_TYPE : job.reportType();
        // 取当前生效解析
        Optional<ReportParseResultRow> active = parses.findActive(reportId);
        // 还没有解析结果
        if (active.isEmpty()) {
            return emptyDetail(reportId, jobType, job.status());
        }
        // 取出生效解析
        ReportParseResultRow parse = active.get();
        // 读出结构
        StructureJson.StructurePayload structure = StructureJson.read(parse.structureJson());
        // 读该版本规则视图
        Optional<ReportRuleService.RuleView> view = rules.view(reportId, parse.parseVersion());
        // 该版本未执行规则则按阻断返回
        if (view.isEmpty()) {
            // 该版本未执行规则：不得视为安全，默认阻断归档。
            // 组装全部指标
            List<IndicatorDto> all = assembler.forParse(parse.id());
            // 未跑规则则默认阻断并返回
            return new ReportDetailRes(
                    reportId, parse.reportType(), job.status(), parse.parseVersion(), parse.active(),
                    parse.parseConfidence(), all, null, null, List.of(), List.of(), true, false, null, null,
                    structure.toSubReportDtos(), structure.sections(), structure.findings(), structure.assessments());
        }
        // 取出规则视图
        ReportRuleService.RuleView v = view.get();
        // 身份冲突：报告可能属于他人，不向调用方返回指标明细。
        boolean conflict = IdentityStatus.CONFLICT.name().equals(v.identityCheck().status());
        // 冲突则隐藏指标
        List<IndicatorDto> indicators = conflict
                ? List.of()
                : assembler.forParse(parse.id());
        // 冲突则隐藏结构
        StructureJson.StructurePayload exposed = conflict ? StructureJson.StructurePayload.empty() : structure;
        // 带回规则结论
        return new ReportDetailRes(
                reportId, parse.reportType(), job.status(), parse.parseVersion(), parse.active(),
                parse.parseConfidence(), indicators, v.identityCheck(), v.criticalCoverage(), v.abnormals(),
                v.criticalHits(), v.archiveBlocked(), v.safeNormalAllowed(), v.blockCode(), v.ruleVersion(),
                exposed.toSubReportDtos(), exposed.sections(), exposed.findings(), exposed.assessments());
    }

    /** 报告的危急事件列表；仅报告所属账号可读。 */
    @Transactional(readOnly = true)
    public CriticalEventsRes criticalEvents(String accountId, String reportId) {
        // 核对账号
        jobs.findById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 带回危急事件
        return new CriticalEventsRes(reportId, rules.criticalEvents(reportId));
    }

    // ---- 内部 ----

    /** 解析版本号与对外任务状态。 */
    private record ParseOutcome(
            /** 解析版本。 */
            int version,
            /** 任务状态。 */
            String status) {
    }

    /** 跑一轮解析、质量门禁和落库。抽取在事务外，写入在一个事务里。 */
    private ParseOutcome runParse(
            String reportId, ParseContext ctx, ReportParser parser, String requestKey, String expectedName,
            String documentHash, String patientId, ReportJobRow jobToInsert, boolean advanceEpoch) {
        // 先取探针
        ProbeReport probeReport = probeOf(parser, ctx);
        // 承接解析结果
        ParseResult result;
        // 执行解析器
        try {
            result = parser.parse(ctx);
        } catch (BusinessException ex) {
            // 解析失败写入清单
            manifests.recordFailureNewTx(manifests.row(
                    reportId, documentHash, failureManifestVersion(),
                    parserType(parser), parserVersion(parser),
                    extractionEngine(parser), extractionEngineVersion(parser),
                    ExtractedDocument.SCHEMA_VERSION,
                    probeReport == null ? 0 : probeReport.totalPages(), 0,
                    probeReport == null ? 0 : probeReport.totalPages(),
                    DocumentQualityStatus.FAILED, List.of(),
                    probeReport == null ? null : probeReport.decision(),
                    probeReport == null ? List.of() : probeReport.reasons(),
                    "EXTRACT_OR_STRUCTURE", String.valueOf(ex.getCode())));
            // 原样抛出
            throw ex;
        }
        // 跑质量门禁
        QualityVerdict quality = ParseQualityGate.evaluate(result);
        // 统计失败页
        int failedPages = result.meta().parseFailedPages().isEmpty()
                ? result.meta().failedPages().size()
                : result.meta().parseFailedPages().size();
        // 没有总页数时至少算一页
        int totalPages = result.meta().totalPages() == null
                ? Math.max(failedPages, 1)
                : result.meta().totalPages();
        // 成功页去掉失败页和低置信页
        int successPages = Math.max(0, totalPages - failedPages - result.meta().lowConfidencePages().size());

        // 质量失败则记清单并拒绝
        if (quality.status() == DocumentQualityStatus.FAILED) {
            // 写入质量失败清单
            manifests.recordFailureNewTx(manifests.row(
                    reportId, documentHash, failureManifestVersion(),
                    parserType(parser), parserVersion(parser),
                    extractionEngine(parser), extractionEngineVersion(parser),
                    ExtractedDocument.SCHEMA_VERSION,
                    totalPages, successPages, failedPages,
                    quality.status(), quality.issues(),
                    probeReport == null ? null : probeReport.decision(),
                    probeReport == null ? List.of() : probeReport.reasons(),
                    "QUALITY_GATE", quality.status().name()));
            // 拒绝本次解析
            throw new BusinessException(ErrorCode.REPORT_PARSE_FAILED,
                    quality.issues().isEmpty() ? "质量门禁未通过" : quality.issues().get(0).message());
        }

        // 人口学在事务外读取
        PatientFactsResolution facts = rules.previewFacts(patientId);
        // 任务、解析结果和规则放在同一个事务里
        return transactionTemplate.execute(status -> persistParsed(
                reportId, parser, requestKey, expectedName, documentHash, result, quality, probeReport,
                totalPages, successPages, failedPages, jobToInsert, advanceEpoch, facts));
    }

    /** 写入任务、解析结果和规则。人口学已经取到。 */
    private ParseOutcome persistParsed(
            String reportId, ReportParser parser, String requestKey, String expectedName, String documentHash,
            ParseResult result, QualityVerdict quality, ProbeReport probeReport, int totalPages, int successPages,
            int failedPages, ReportJobRow jobToInsert, boolean advanceEpoch, PatientFactsResolution facts) {
        // 新建任务和解析结果一起提交
        if (jobToInsert != null) {
            jobs.insert(jobToInsert);
        }
        // 重解析先升版本，失败则和结果一起回滚
        if (advanceEpoch) {
            jobs.bumpEpoch(reportId);
        }
        // 新版本号
        int version = parses.maxVersion(reportId) + 1;
        // 通过才激活
        boolean activate = quality.passed();
        // 激活前关掉旧版本
        if (activate) {
            parses.deactivatePrevious(reportId);
        }
        // 生成解析编号
        String parseId = "prs_" + Ids.newCompact();
        // 通过记已解析，否则记质量状态
        String parseStatus = activate ? STATUS_PARSED : quality.status().name();
        // 写入解析结果
        parses.insertParseResult(new ReportParseResultRow(
                parseId, reportId, version, activate, result.reportType().name(),
                result.parseConfidence(), parseStatus, requestKey, StructureJson.write(result.structure()),
                resolveSpecimenTime(result)));
        // 准备指标行
        List<ReportIndicatorRow> rows = new ArrayList<>();
        // 准备证据行
        List<ReportSourceEvidenceRow> evidences = new ArrayList<>();
        // 准备交给规则的指标
        List<IdentifiedIndicator> identified = new ArrayList<>();
        // 逐条指标落行
        for (ParsedIndicator ind : result.indicators()) {
            // 生成指标编号
            String indicatorId = "ind_" + Ids.newCompact();
            // 加入指标行
            rows.add(toRow(indicatorId, parseId, reportId, version, ind));
            // 有证据则记下
            if (ind.evidence() != null) {
                evidences.add(toEvidenceRow(indicatorId, ind.evidence()));
            }
            // 交给规则识别
            identified.add(new IdentifiedIndicator(indicatorId, ind));
        }
        // 写入指标
        parses.insertIndicators(rows);
        // 逐条写入证据
        evidences.forEach(parses::insertEvidence);
        // 写入解析清单
        manifests.record(manifests.row(
                reportId, documentHash, version,
                parserType(parser), parserVersion(parser),
                extractionEngine(parser), extractionEngineVersion(parser),
                ExtractedDocument.SCHEMA_VERSION,
                totalPages, successPages, failedPages,
                quality.status(), quality.issues(),
                probeReport == null ? null : probeReport.decision(),
                probeReport == null ? List.of() : probeReport.reasons(),
                activate ? "" : "QUALITY_GATE",
                activate ? "" : quality.status().name()));
        // 未通过则转人工复核
        if (!activate) {
            moveJobStatus(reportId, STATUS_NEED_MANUAL_REVIEW);
            return new ParseOutcome(version, STATUS_NEED_MANUAL_REVIEW);
        }
        // 按读到的状态标记已解析
        moveJobStatus(reportId, STATUS_PARSED);
        // 用已经取到的人口学写规则
        SafetyVerdict verdict = rules.apply(reportId, version, result, identified, expectedName, facts);
        // 没有出口状态则保持已解析
        String jobStatus = verdict.status() == null ? STATUS_PARSED : verdict.status().name();
        return new ParseOutcome(version, jobStatus);
    }

    /** 按读到的任务状态改写。没改到就拒绝。 */
    private void moveJobStatus(String reportId, String target) {
        // 读出当前状态
        String current = jobs.findById(reportId)
                .map(ReportJobRow::status)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 状态已被别人改掉就拒绝
        if (!jobs.updateStatus(reportId, current, target)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "报告状态已被其他实例更新");
        }
    }

    /**
     * 只为清单取探针；业务失败记成没有探针，其他运行时错误继续抛出。
     */
    static ProbeReport probeOf(ReportParser parser, ParseContext ctx) {
        // 探针失败则记成没有探针
        try {
            // 原生 PDF 用上次探针
            if (parser instanceof NativePdfParser nativePdf) {
                return nativePdf.lastProbe(ctx);
            }
            // 版面识别仅 PDF 才探针
            if (parser instanceof OcrLayoutParser ocr) {
                return ocr.probeIfPdf(ctx);
            }
            // 其余解析器没有探针
            return null;
        } catch (BusinessException e) {
            // 业务失败不当作有探针
            return null;
        }
    }

    /** 解析器类型名。 */
    private static String parserType(ReportParser parser) {
        // 原生 PDF
        if (parser instanceof NativePdfParser) {
            return NativePdfParser.PARSER_TYPE;
        }
        // 版面识别
        if (parser instanceof OcrLayoutParser) {
            return OcrLayoutParser.PARSER_TYPE;
        }
        // 其余用类名
        return parser.getClass().getSimpleName();
    }

    /** 解析器版本。 */
    private static String parserVersion(ReportParser parser) {
        // 原生 PDF
        if (parser instanceof NativePdfParser) {
            return NativePdfParser.PARSER_VERSION;
        }
        // 版面识别
        if (parser instanceof OcrLayoutParser) {
            return OcrLayoutParser.PARSER_VERSION;
        }
        // 其余按 1.0.0
        return "1.0.0";
    }

    /** 抽取引擎名。版面识别才有。 */
    private static String extractionEngine(ReportParser parser) {
        // 版面识别用抽取引擎
        if (parser instanceof OcrLayoutParser) {
            return FakeDocumentExtractionAdapter.ENGINE;
        }
        // 其余没有引擎
        return "";
    }

    /** 抽取引擎版本。版面识别才有。 */
    private static String extractionEngineVersion(ReportParser parser) {
        // 版面识别带引擎版本
        if (parser instanceof OcrLayoutParser) {
            return FakeDocumentExtractionAdapter.ENGINE_VERSION;
        }
        // 其余没有引擎版本
        return "";
    }

    /** 失败 Manifest 使用负版本号，避免与正式 parse_version 唯一约束冲突。 */
    private static int failureManifestVersion() {
        // 负号加随机尾数
        return -1 - (int) (Math.abs(UUID.randomUUID().getLeastSignificantBits()) % 1_000_000_000L);
    }

    /** 趋势排序时间：优先 meta.specimenTime，否则取指标 reportTime 最早值。 */
    static Instant resolveSpecimenTime(ParseResult result) {
        // 元数据上有标本时间就用它
        if (result.meta() != null && result.meta().specimenTime() != null) {
            return result.meta().specimenTime();
        }
        // 否则取指标报告时间最早值
        return result.indicators().stream()
                .map(ParsedIndicator::reportTime)
                .filter(Objects::nonNull)
                .min(Instant::compareTo)
                .orElse(null);
    }

    /** 没有解析结果时的空详情。 */
    private static ReportDetailRes emptyDetail(String reportId, String jobType, String status) {
        // 版本为 0 且阻断归档
        return new ReportDetailRes(
                reportId, jobType, status, 0, false, 0.0, List.of(),
                null, null, List.of(), List.of(), true, false, null, null,
                List.of(), List.of(), List.of(), List.of());
    }

    /** 同键回放。摘要不一致则冲突。 */
    private CreateReportRes replay(ReportJobRow existing, String hash) {
        // 摘要不一致
        if (!hash.equals(existing.requestHash())) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "同一 Idempotency-Key 的请求内容不一致");
        }
        // 取当前生效版本，没有则为 0
        int version = parses.findActive(existing.reportId()).map(ReportParseResultRow::parseVersion).orElse(0);
        // 按已入库状态回放
        return new CreateReportRes(existing.reportId(), existing.status(), version);
    }

    /** 空类型按检验组合，无法识别则拒绝。 */
    private ReportType resolveType(String raw) {
        // 没传就用检验组合
        if (!StringUtils.hasText(raw)) {
            return ReportType.LAB_PANEL;
        }
        // 去空白并转大写
        String normalized = raw.strip().toUpperCase(Locale.ROOT);
        // 按枚举名解析
        try {
            return ReportType.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            // 不认识的类型
            throw new BusinessException(ErrorCode.REPORT_TYPE_UNSUPPORTED, "不支持的报告类型");
        }
    }

    /** 按配置校验上传文件。 */
    private UploadGuard.Kind checkFile(UploadedFile file) {
        // 文件不能空
        if (file == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "file 不能为空");
        }
        // 读取解析配置
        ReportProperties.Parse p = properties.getParse();
        // 校验名称、类型、大小和文本夹具
        return UploadGuard.check(
                file.fileName(), file.contentType(), file.content(), p.getMaxFileBytes(), p.isAllowTextFixture());
    }

    /** 整理期望姓名。过长则拒绝。 */
    private static String normalizeExpectedName(String raw) {
        // 空白当没传
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        // 去掉首尾空白
        String name = raw.strip();
        // 超过 128 字
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "expectedPatientName 过长");
        }
        // 返回整理后的姓名
        return name;
    }

    /** 用患者、类型、姓名和文件内容做摘要。 */
    private static String requestHash(String patientId, ReportType type, String expectedName, byte[] content) {
        // 拼前缀字节
        byte[] prefix = (patientId + "\n" + type.name() + "\n" + (expectedName == null ? "" : expectedName) + "\n")
                .getBytes(StandardCharsets.UTF_8);
        // 前缀接上文件内容的空位
        byte[] all = java.util.Arrays.copyOf(prefix, prefix.length + content.length);
        // 把内容拷到前缀后面
        System.arraycopy(content, 0, all, prefix.length, content.length);
        // 计算摘要
        return Digests.sha256Hex(all);
    }

    /** 把解析指标转成入库行。 */
    private static ReportIndicatorRow toRow(
            String id, String parseId, String reportId, int version, ParsedIndicator i) {
        // 取出分项置信度
        FieldConfidence c = i.confidence();
        // 组装指标行
        return new ReportIndicatorRow(
                id, parseId, reportId, version,
                i.rawName(), i.rawValue(), i.rawUnit(), i.canonicalCode(), i.specimenType(),
                i.normalizedValue(), i.normalizedUnit(), i.normalizationStatus(), i.refLow(), i.refHigh(),
                c.ocr(), c.structure(), c.extraction(), c.normalization(),
                c.name(), c.value(), c.unit(), c.refRange(), i.subReportId(), i.reportTime());
    }

    /** 把原文证据转成入库行。 */
    private ReportSourceEvidenceRow toEvidenceRow(String indicatorId, SourceEvidence ev) {
        // 区域默认空
        String regionJson = null;
        // 有区域才序列化
        if (ev.region() != null) {
            // 区域写成 JSON
            try {
                regionJson = json.writeValueAsString(ev.region());
            } catch (JsonProcessingException e) {
                // 序列化失败
                throw new IllegalStateException(e);
            }
        }
        // 组装证据行
        return new ReportSourceEvidenceRow(
                "evd_" + Ids.newCompact(),
                indicatorId, ev.pageIndex(), ev.rawText(), regionJson);
    }

}