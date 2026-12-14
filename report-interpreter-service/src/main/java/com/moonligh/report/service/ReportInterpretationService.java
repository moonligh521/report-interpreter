package com.moonligh.report.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.TriggerInterpretationReq;
import com.moonligh.report.api.res.CorrectionPayload;
import com.moonligh.report.api.res.CriticalAlertPayload;
import com.moonligh.report.api.res.CriticalHitRes;
import com.moonligh.report.api.res.DonePayload;
import com.moonligh.report.api.res.ErrorPayload;
import com.moonligh.report.api.res.EvidenceRes;
import com.moonligh.report.api.res.IndicatorSummary;
import com.moonligh.report.api.res.InterpretationBlockRes;
import com.moonligh.report.api.res.InterpretationDeltaPayload;
import com.moonligh.report.api.res.InterpretationRes;
import com.moonligh.report.api.res.PinnedVersions;
import com.moonligh.report.api.res.ReportEventPayload;
import com.moonligh.report.api.res.StructuredResultPayload;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.interpret.BlockVerdict;
import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.ClaimedStatus;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.EvidenceItem;
import com.moonligh.report.domain.interpret.GuardOutcome;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationModel;
import com.moonligh.report.domain.interpret.InterpretationOutputGuard;
import com.moonligh.report.domain.interpret.InterpretationStatus;
import com.moonligh.report.domain.interpret.InterpretationStore;
import com.moonligh.report.domain.interpret.InterpretationTemplates;
import com.moonligh.report.domain.interpret.InterpretationVersions;
import com.moonligh.report.domain.interpret.ValidationStatus;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.kb.HybridRecall;
import com.moonligh.report.domain.kb.KbChunkStore;
import com.moonligh.report.domain.kb.KbReleaseStore;
import com.moonligh.report.domain.kb.KnowledgeChunk;
import com.moonligh.report.domain.kb.RecallEmptyReason;
import com.moonligh.report.domain.kb.RecallFilter;
import com.moonligh.report.domain.kb.RecallQuery;
import com.moonligh.report.domain.kb.RecallResult;
import com.moonligh.report.domain.parse.ReportParseStore;
import com.moonligh.report.domain.rule.CriticalStatus;
import com.moonligh.report.domain.rule.ReferenceStatus;
import com.moonligh.report.domain.rule.RuleExecutionStore;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportIndicatorRow;
import com.moonligh.report.infrastructure.persistence.ReportInterpretationBlockRow;
import com.moonligh.report.infrastructure.persistence.ReportInterpretationEvidenceRow;
import com.moonligh.report.infrastructure.persistence.ReportInterpretationRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;
import com.moonligh.report.infrastructure.persistence.ReportRuleExecutionRow;
import com.moonligh.consult.framework.Ids;

/**
 * 报告解读编排：规则出口 → 事实 → Hybrid RAG（结构化过滤、fail-closed）→ 模型草稿 → OutputGuard → 钉死版本落库。
 *
 * <p>安全边界：危急提醒、复核提示、免责声明由 Java 模板产出，不依赖模型；模型块只有通过 Guard 才外发；
 * 解读与纠正流程从不删除 / 改写 critical_event（本服务不依赖也不引用危急事件的写接口）。
 */
@Service
public class ReportInterpretationService {

    private static final Logger LOG = LoggerFactory.getLogger(ReportInterpretationService.class);
    private static final String EVIDENCE_PREFIX = "evd-";
    private static final int SNIPPET_MAX = 1000;
    private static final String CORRECTION_REINTERPRETED = "REINTERPRETED";

    private final ReportJobStore jobs;
    private final ReportParseStore parses;
    private final RuleExecutionStore executions;
    private final ReportRuleService rules;
    private final HybridRecall recall;
    private final KbChunkStore kbStore;
    private final KbReleaseStore kbReleaseStore;
    private final InterpretationModel model;
    private final InterpretationOutputGuard guard;
    private final InterpretationStore store;
    private final ReportProperties properties;
    private final Clock clock;
    private final ArchiveOutboxService archive;
    private final ReportEventService events;
    private final ReportLifecycleService lifecycle;
    private final TransactionTemplate transactionTemplate;

    public ReportInterpretationService(
            ReportJobStore jobs, ReportParseStore parses, RuleExecutionStore executions, ReportRuleService rules,
            HybridRecall recall, KbChunkStore kbStore, KbReleaseStore kbReleaseStore,
            InterpretationModel model, InterpretationOutputGuard guard,
            InterpretationStore store, ReportProperties properties, Clock clock,
            ArchiveOutboxService archive, ReportEventService events, ReportLifecycleService lifecycle,
            PlatformTransactionManager transactionManager) {
        this.archive = archive;
        this.events = events;
        this.lifecycle = lifecycle;
        this.jobs = jobs;
        this.parses = parses;
        this.executions = executions;
        this.rules = rules;
        this.recall = recall;
        this.kbStore = kbStore;
        this.kbReleaseStore = kbReleaseStore;
        this.model = model;
        this.guard = guard;
        this.store = store;
        this.properties = properties;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 解读视图：code 为 null 表示 Result.code=200，否则为 4105 / 4107。 */
    public record InterpretationView(
            /** 解读响应。 */
            InterpretationRes data,
            /** 结果码，空表示成功。 */
            Integer code) {
    }

    /** 触发一次解读。同幂等键回放。模型调用发生在事务提交之后。 */
    public InterpretationView trigger(
            String accountId, String reportId, String idempotencyKey, TriggerInterpretationReq req) {
        // 先读库并提交，避免模型调用占着事务
        TriggerPrep prep = transactionTemplate.execute(
                status -> loadTrigger(accountId, reportId, idempotencyKey, req));
        // 同键已有解读则回放
        if (prep.replay() != null) {
            return prep.replay();
        }
        // 事务已结束，再调用模型
        GuardOutcome outcome = guard.guard(model, prep.ctx(), properties.getInterpretation().getMaxAttempts());
        // 记下被拦住的块
        logRejected(reportId, outcome);
        // 先放模板块
        List<DraftBlock> emitted = new ArrayList<>(javaLeadBlocks(prep.ctx(), prep.rule()));
        // 再放通过守卫的模型块
        emitted.addAll(outcome.passed());
        // 最后加免责声明
        emitted.add(javaBlock(ClaimType.DISCLAIMER, null, InterpretationTemplates.DISCLAIMER));
        // 通过且知识库为空则降级，否则按守卫结论
        InterpretationStatus interpretationStatus = outcome.overall() == ValidationStatus.VALID
                ? (prep.ctx().kbEmpty() ? InterpretationStatus.DEGRADED : InterpretationStatus.VALID)
                : InterpretationStatus.from(outcome.overall());
        // 未通过给无效码，通过但有危急给危急码
        Integer code = interpretationStatus.passed()
                ? (prep.rule().criticalHits().isEmpty()
                        ? null
                        : Integer.valueOf(ErrorCode.REPORT_CRITICAL_HIT.getCode()))
                : Integer.valueOf(ErrorCode.REPORT_INTERPRETATION_INVALID.getCode());
        // 组装解读主行
        ReportInterpretationRow row = new ReportInterpretationRow(
                "itp_" + Ids.newCompact(), reportId, prep.parse().parseVersion(),
                idempotencyKey, interpretationStatus.name(), code, pinnedKbVersion(), prep.rule().ruleVersion(),
                InterpretationVersions.PROMPT_VERSION, InterpretationVersions.PARSER_VERSION,
                InterpretationVersions.SCHEMA_VERSION, null);
        // 组装块行
        List<ReportInterpretationBlockRow> blockRows = toBlockRows(row.interpretationId(), emitted);
        // 组装证据行
        List<ReportInterpretationEvidenceRow> evidenceRows =
                toEvidenceRows(row.interpretationId(), emitted, prep.kbEvidence());
        // 短事务写入。模型调用已经结束
        return transactionTemplate.execute(status -> saveTrigger(
                prep, row, blockRows, evidenceRows, interpretationStatus));
    }

    /** 读出解读所需的任务、规则和依据。同键已存在则只带回放。 */
    private TriggerPrep loadTrigger(
            String accountId, String reportId, String idempotencyKey, TriggerInterpretationReq req) {
        // 锁 job 行，拿到当前 epoch
        ReportJobRow job = jobs.lockById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 查同键是否已解读
        Optional<ReportInterpretationRow> replay = store.findByIdempotency(job.reportId(), idempotencyKey);
        // 已有则回放，不再生成
        if (replay.isPresent()) {
            return TriggerPrep.replay(toView(replay.get()));
        }
        // 取当前生效解析
        ReportParseResultRow parse = parses.findActive(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "报告尚无解析结果"));
        // 取该版本规则
        ReportRuleService.RuleView rule = rules.view(reportId, parse.parseVersion())
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_RULE_PENDING_REVIEW, "报告规则尚未执行"));
        // 身份冲突则拒绝解读
        if ("CONFLICT".equals(rule.identityCheck().status())) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_CONFLICT, "报告身份与就诊人冲突，不予解读");
        }
        // 身份缺失则拒绝解读
        if ("MISSING".equals(rule.identityCheck().status())) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_MISSING, "报告缺少身份信息，不予解读");
        }
        // 选出要解读的指标
        List<IndicatorFact> facts = selectFacts(buildFacts(reportId, parse), req);
        // 按指标召回依据
        List<EvidenceItem> kbEvidence = recallEvidence(facts, job);
        // 没有依据且不允许降级
        if (kbEvidence.isEmpty() && !properties.getInterpretation().isAllowDegraded()) {
            throw new BusinessException(ErrorCode.REPORT_KB_UNAVAILABLE, "知识库无可引用依据，且不允许无依据解读");
        }
        // 没有阻断码才允许正常结论
        boolean normalClaimsAllowed = rule.blockCode() == null;
        // 组装解读上下文
        InterpretationContext ctx = new InterpretationContext(facts, kbEvidence, normalClaimsAllowed);
        return new TriggerPrep(null, job, parse, rule, facts, kbEvidence, ctx);
    }

    /** 重新锁定任务后写入解读、档案和事件。同键冲突则回放。 */
    private InterpretationView saveTrigger(
            TriggerPrep prep, ReportInterpretationRow row, List<ReportInterpretationBlockRow> blockRows,
            List<ReportInterpretationEvidenceRow> evidenceRows, InterpretationStatus interpretationStatus) {
        // 再次锁定，事件序号用这次读到的 epoch
        ReportJobRow job = jobs.lockById(prep.job().reportId())
                .filter(j -> j.accountId().equals(prep.job().accountId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 模型调用期间可能已有同键写入
        Optional<ReportInterpretationRow> replay = store.findByIdempotency(job.reportId(), row.idempotencyKey());
        // 已有则回放，不再插第二份
        if (replay.isPresent()) {
            return toView(replay.get());
        }
        // 取上一版解读，供纠正事件
        Optional<ReportInterpretationRow> previous = store.findLatest(job.reportId());
        // 写入解读、块和证据
        try {
            store.save(row, blockRows, evidenceRows);
        } catch (DuplicateKeyException e) {
            // 并发同键：以先入库者为准回放
            return toView(store.findByIdempotency(job.reportId(), row.idempotencyKey()).orElseThrow(() -> e));
        }
        // 档案和事件与这次写入同一事务
        publish(job, prep.parse(), prep.rule(), row, interpretationStatus, prep.facts(), blockRows, previous);
        return toView(row, blockRows, evidenceRows);
    }

    /** 一次解读开写之前读到的材料。回放时其余字段为空。 */
    private record TriggerPrep(
            /** 已有解读的回放。空表示还要生成。 */
            InterpretationView replay,
            /** 报告任务。 */
            ReportJobRow job,
            /** 当前生效解析。 */
            ReportParseResultRow parse,
            /** 该版本规则。 */
            ReportRuleService.RuleView rule,
            /** 要解读的指标。 */
            List<IndicatorFact> facts,
            /** 召回到的依据。 */
            List<EvidenceItem> kbEvidence,
            /** 交给模型的上下文。 */
            InterpretationContext ctx) {

        /** 只带回放，不再生成。 */
        private static TriggerPrep replay(InterpretationView view) {
            return new TriggerPrep(view, null, null, null, null, null, null);
        }
    }

    /** 解读完成后的同事务副作用：档案 Outbox 入队（仅 MATCHED 且放行）与事件落库。 */
    private void publish(
            ReportJobRow job, ReportParseResultRow parse, ReportRuleService.RuleView rule,
            ReportInterpretationRow row, InterpretationStatus status, List<IndicatorFact> facts,
            List<ReportInterpretationBlockRow> blockRows, Optional<ReportInterpretationRow> previous) {
        // 取身份状态
        String identityStatus = rule.identityCheck().status();
        // 门禁放行才入档案队列
        Optional<ReportArchiveOutboxRow> outbox = archive.enqueueIfAllowed(
                job, parse, identityStatus, rule.archiveBlocked(), row.interpretationId(), status.passed());

        // 准备要落库的事件
        List<ReportEventPayload> payloads = new ArrayList<>();
        // 有上一版则发纠正事件
        previous.ifPresent(p -> payloads.add(new CorrectionPayload(
                p.interpretationId(), row.interpretationId(), CORRECTION_REINTERPRETED)));
        // 发结构化结果
        payloads.add(new StructuredResultPayload(
                parse.parseVersion(), identityStatus,
                facts.stream().map(f -> new IndicatorSummary(
                        f.canonicalCode(), f.value() == null ? null : f.value().stripTrailingZeros(), f.unit(),
                        f.reference().name(), f.critical())).toList()));
        // 收集当前危急指标码
        List<String> criticalCodes = facts.stream().filter(IndicatorFact::critical)
                .map(IndicatorFact::canonicalCode).toList();
        // 危急提醒按下标对码
        int alertIndex = 0;
        // 已校验的块才变成事件
        for (ReportInterpretationBlockRow b : blockRows) {
            // 只有已校验（VALID）的块才会成为事件；非 VALID 永不外发。
            if (!ValidationStatus.VALID.name().equals(b.validationStatus())) {
                continue;
            }
            // 危急块发危急提醒
            if (ClaimType.CRITICAL_ALERT.name().equals(b.claimType())) {
                payloads.add(new CriticalAlertPayload(
                        row.interpretationId(), b.blockId(), criticalCodeAt(criticalCodes, alertIndex++),
                        b.content()));
            } else {
                // 其余块发解读增量
                payloads.add(new InterpretationDeltaPayload(
                        row.interpretationId(), b.blockId(), b.claimType(), b.content(), splitIds(b.evidenceIds()),
                        b.validationStatus()));
            }
        }
        // 通过则发完成
        if (status.passed()) {
            payloads.add(new DonePayload(
                    row.interpretationId(), ReportLifecycleService.COMPLETED,
                    outbox.map(ReportArchiveOutboxRow::status).orElse(ReportLifecycleService.BLOCKED),
                    lifecycle.criticalReadStatus(job.reportId())));
        } else {
            // 未通过则发错误
            payloads.add(new ErrorPayload(
                    row.interpretationId(), ErrorCode.REPORT_INTERPRETATION_INVALID.getCode(), status.name()));
        }
        // 按当前阶段追加事件
        events.append(job.reportId(), job.epoch(), payloads);
    }

    /** 危急提醒块与危急事实按 javaLeadBlocks 的产出顺序一一对应；对不上时为空串（不影响外发）。 */
    private static String criticalCodeAt(List<String> criticalCodes, int index) {
        // 下标对得上才取码
        return index < criticalCodes.size() ? criticalCodes.get(index) : "";
    }

    /** 查这份报告最近一次解读。 */
    @Transactional(readOnly = true)
    public InterpretationView latest(String accountId, String reportId) {
        // 核对账号
        ownedJob(accountId, reportId);
        // 取最近一次，没有则拒绝
        ReportInterpretationRow row = store.findLatest(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "该报告尚无解读"));
        // 组装视图
        return toView(row);
    }

    // ---- 事实 ----

    /** 核对报告属于当前账号。 */
    private ReportJobRow ownedJob(String accountId, String reportId) {
        // 不属于则拒绝
        return jobs.findById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
    }

    /** 用当前版本的指标和规则拼事实。 */
    private List<IndicatorFact> buildFacts(String reportId, ReportParseResultRow parse) {
        // 只留本版本的规则执行
        List<ReportRuleExecutionRow> execs = executions.listByReport(reportId).stream()
                .filter(r -> r.parseVersion() == parse.parseVersion())
                .toList();
        // 收集事实
        List<IndicatorFact> facts = new ArrayList<>();
        // 逐条指标拼事实
        for (ReportIndicatorRow ind : parses.listIndicators(parse.id())) {
            // 没有标准码或数值则跳过
            if (ind.canonicalCode() == null || ind.normalizedValue() == null) {
                continue;
            }
            // 对上这条指标的规则
            ReportRuleExecutionRow exec = execs.stream()
                    .filter(e -> ind.id().equals(e.indicatorId()))
                    .findFirst()
                    .orElse(null);
            // 收进事实
            facts.add(new IndicatorFact(
                    ind.id(), ind.canonicalCode(), ind.rawName(), ind.normalizedValue(), ind.normalizedUnit(),
                    ind.refLow(), ind.refHigh(), referenceOf(exec), isCritical(exec)));
        }
        // 返回事实
        return facts;
    }

    /** 读参考区间结论。没有则未知。 */
    private static ReferenceStatus referenceOf(ReportRuleExecutionRow exec) {
        // 没有执行记录
        if (exec == null) {
            return ReferenceStatus.UNKNOWN;
        }
        // 按名称解析
        try {
            return ReferenceStatus.valueOf(exec.referenceResult());
        } catch (IllegalArgumentException e) {
            // 认不出则未知
            return ReferenceStatus.UNKNOWN;
        }
    }

    /** 规则结论是否为危急。 */
    private static boolean isCritical(ReportRuleExecutionRow exec) {
        // 有危急前缀才算危急
        return exec != null && exec.criticalResult() != null
                && exec.criticalResult().startsWith(CriticalStatus.CRITICAL.name() + "_");
    }

    /** focus 非空时只保留点名指标；危急指标无论是否被点名都保留，不可被隐藏。 */
    private static List<IndicatorFact> selectFacts(List<IndicatorFact> all, TriggerInterpretationReq req) {
        // 没点名则空列表
        List<String> focus = req == null || req.focusCanonicalCodes() == null ? List.of() : req.focusCanonicalCodes();
        // 收集点名指标码
        Set<String> wanted = new HashSet<>();
        // 逐个收入点名
        for (String c : focus) {
            // 空白不算
            if (StringUtils.hasText(c)) {
                // 去空白并转成大写
                wanted.add(c.strip().toUpperCase(Locale.ROOT));
            }
        }
        // 没点名则全留，否则留危急和点名
        List<IndicatorFact> picked = wanted.isEmpty()
                ? all
                : all.stream()
                        .filter(f -> f.critical() || wanted.contains(f.canonicalCode().toUpperCase(Locale.ROOT)))
                        .toList();
        // 没有可解读的指标
        if (picked.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "没有可解读的指标");
        }
        // 返回选中的事实
        return picked;
    }

    // ---- 召回 ----

    /** 按指标码逐个做结构化过滤召回；任何一个指标召回为空都不会退回全库。 */
    private List<EvidenceItem> recallEvidence(List<IndicatorFact> facts, ReportJobRow job) {
        // 收集指标码
        Set<String> codes = new LinkedHashSet<>();
        // 按出现顺序去重
        facts.forEach(f -> codes.add(f.canonicalCode()));
        // 取检验专科
        String specialty = properties.getInterpretation().getLabSpecialty();
        // 收集依据
        List<EvidenceItem> evidence = new ArrayList<>();
        // 记下已收过的分片
        Set<String> seen = new HashSet<>();
        // 按指标码逐个召回
        for (String code : codes) {
            // 只按该指标过滤，不退回全库
            RecallResult r = recall.searchWithReport(RecallQuery.byFilterOnly(), RecallFilter.ofIndicator(code, specialty));
            // 知识库不可用只记机器日志
            if (r.emptyReason() == RecallEmptyReason.STORE_UNAVAILABLE) {
                LOG.warn("kb recall store unavailable report={} filter={}", job.reportId(), r.filterExpr());
            }
            // 逐片收依据
            for (KnowledgeChunk c : r.chunks()) {
                // 同一分片只留一次
                if (seen.add(c.chunkId())) {
                    // 加入依据
                    evidence.add(toEvidence(c));
                }
            }
        }
        // 返回依据
        return evidence;
    }

    /** 分片转成依据，摘录最长 1000 字。 */
    private static EvidenceItem toEvidence(KnowledgeChunk c) {
        // 摘录最长 1000 字
        String snippet = c.content().length() > SNIPPET_MAX ? c.content().substring(0, SNIPPET_MAX) : c.content();
        // 组装依据
        return new EvidenceItem(EVIDENCE_PREFIX + c.chunkId(), c.docId(), c.title(), snippet, c.url(), c.indicatorCode());
    }

    /** 钉住当前知识库版本。不可用则标明。 */
    private String pinnedKbVersion() {
        // 取当前版本，没有则空版本
        try {
            return kbStore.currentKbVersion(clock.instant()).orElse(InterpretationVersions.KB_EMPTY);
        } catch (RuntimeException e) {
            // 知识库不可用
            return InterpretationVersions.KB_UNAVAILABLE;
        }
    }

    // ---- Java 模板块 ----

    /** 用模板先放危急、历史危急、降级和待复核提示。 */
    private List<DraftBlock> javaLeadBlocks(InterpretationContext ctx, ReportRuleService.RuleView rule) {
        // 收集模板块
        List<DraftBlock> out = new ArrayList<>();
        // 记下本版危急指标
        Set<String> currentCritical = new HashSet<>();
        // 本版危急逐条出提醒
        for (IndicatorFact f : ctx.facts()) {
            // 危急才出提醒
            if (f.critical()) {
                // 记下指标码
                currentCritical.add(f.canonicalCode());
                // 加危急提醒块
                out.add(new DraftBlock(
                        newBlockId(), ClaimType.CRITICAL_ALERT, f.canonicalCode(), ClaimedStatus.CRITICAL,
                        f.value(), f.unit(), InterpretationTemplates.criticalAlertText(f), List.of()));
            }
        }
        // 已登记但不在本版的危急仍提示
        for (CriticalHitRes hit : rule.criticalHits()) {
            // 本版已没有这条危急
            if (!currentCritical.contains(hit.canonicalCode())) {
                // 纠正 / 重解析后当前版本不再危急，但已登记的危急事件不撤销：仍提示，不降级为“已解除”。
                out.add(javaBlock(ClaimType.NOTICE, null, InterpretationTemplates.historicalCriticalNotice(hit.canonicalCode())));
                // 同一码只提示一次
                currentCritical.add(hit.canonicalCode());
            }
        }
        // 知识库为空则提示降级
        if (ctx.kbEmpty()) {
            // 加降级提示
            out.add(javaBlock(ClaimType.NOTICE, null, InterpretationTemplates.DEGRADE_NOTICE));
        }
        // 不能下正常结论则提示待复核
        if (!ctx.safeNormalAllowed()) {
            // 加待复核提示
            out.add(javaBlock(ClaimType.NOTICE, null, InterpretationTemplates.PENDING_REVIEW_NOTICE));
        }
        // 返回模板块
        return out;
    }

    /** 组装一条模板块。 */
    private static DraftBlock javaBlock(ClaimType type, String code, String text) {
        // 无证据的模板块
        return new DraftBlock(newBlockId(), type, code, ClaimedStatus.NONE, null, null, text, List.of());
    }

    /** 生成块编号。 */
    private static String newBlockId() {
        // 加块前缀
        return "blk_" + Ids.newCompact();
    }

    // ---- 落库 / 视图 ----

    /** 模板块和通过的块转成入库行。 */
    private static List<ReportInterpretationBlockRow> toBlockRows(String interpretationId, List<DraftBlock> blocks) {
        // 收集块行
        List<ReportInterpretationBlockRow> rows = new ArrayList<>();
        // 块序号从 0 起
        int seq = 0;
        // 按顺序写入
        for (DraftBlock b : blocks) {
            // 加入块行
            rows.add(new ReportInterpretationBlockRow(
                    "ibk_" + Ids.newCompact(), interpretationId, seq++,
                    newBlockId(), b.claimType().name(), b.text(), String.join(",", b.evidenceIds()),
                    ValidationStatus.VALID.name()));
        }
        // 返回块行
        return rows;
    }

    /** 只保留被块引用的依据行。 */
    private static List<ReportInterpretationEvidenceRow> toEvidenceRows(
            String interpretationId, List<DraftBlock> blocks, List<EvidenceItem> pool) {
        // 收集被引用的依据编号
        Set<String> cited = new LinkedHashSet<>();
        // 按块汇总引用
        blocks.forEach(b -> cited.addAll(b.evidenceIds()));
        // 收集证据行
        List<ReportInterpretationEvidenceRow> rows = new ArrayList<>();
        // 逐个对上依据池
        for (String id : cited) {
            // 命中则写入证据行
            pool.stream().filter(e -> e.evidenceId().equals(id)).findFirst().ifPresent(e -> rows.add(
                    new ReportInterpretationEvidenceRow(
                            "iev_" + Ids.newCompact(), interpretationId,
                            e.evidenceId(), e.docId(), e.title(), e.snippet(), e.url())));
        }
        // 返回证据行
        return rows;
    }

    /** 按编号读出块和证据再组装视图。 */
    private InterpretationView toView(ReportInterpretationRow row) {
        // 读出块和证据
        return toView(row, store.listBlocks(row.interpretationId()), store.listEvidence(row.interpretationId()));
    }

    /** 把解读行、块和证据组装成视图。 */
    private InterpretationView toView(
            ReportInterpretationRow row, List<ReportInterpretationBlockRow> blocks,
            List<ReportInterpretationEvidenceRow> evidence) {
        // 组装解读响应
        InterpretationRes res = new InterpretationRes(
                row.interpretationId(), row.status(),
                new PinnedVersions(
                        row.kbVersion(), row.ruleVersion(), row.promptVersion(), row.parserVersion(),
                        row.schemaVersion()),
                blocks.stream()
                        .map(b -> new InterpretationBlockRes(
                                b.blockId(), b.claimType(), b.content(), splitIds(b.evidenceIds()), b.validationStatus()))
                        .toList(),
                evidence.stream()
                        .map(e -> new EvidenceRes(
                                e.evidenceId(), e.docId(), e.title(), e.snippet(), e.url(),
                                kbReleaseStore.isRetired(e.docId())))
                        .toList());
        // 带上结果码
        return new InterpretationView(res, row.resultCode());
    }

    /** 把逗号分隔的依据编号拆开。 */
    private static List<String> splitIds(String joined) {
        // 空白则空列表
        if (!StringUtils.hasText(joined)) {
            return List.of();
        }
        // 按逗号拆开并丢掉空白
        return Arrays.stream(joined.split(",")).filter(StringUtils::hasText).toList();
    }

    /** 记下被守卫拒绝的块，不写正文。 */
    private static void logRejected(String reportId, GuardOutcome outcome) {
        // 逐条拒绝只记机器码
        for (BlockVerdict v : outcome.rejected()) {
            // 仅记录机器码与报告号，不记录文本（可能含患者数据 / 被篡改的内容）。
            LOG.warn("interpretation guard rejected report={} status={} reason={} attempts={}",
                    reportId, v.status(), v.reason(), outcome.attempts());
        }
    }
}
