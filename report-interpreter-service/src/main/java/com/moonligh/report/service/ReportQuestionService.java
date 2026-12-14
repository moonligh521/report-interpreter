package com.moonligh.report.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.req.AskQuestionReq;
import com.moonligh.report.api.res.AskQuestionRes;
import com.moonligh.report.api.res.EvidenceRes;
import com.moonligh.report.api.res.InterpretationBlockRes;
import com.moonligh.report.api.res.PinnedVersions;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.interpret.ClaimType;
import com.moonligh.report.domain.interpret.DraftBlock;
import com.moonligh.report.domain.interpret.EvidenceItem;
import com.moonligh.report.domain.interpret.GuardOutcome;
import com.moonligh.report.domain.interpret.IndicatorFact;
import com.moonligh.report.domain.interpret.InterpretationContext;
import com.moonligh.report.domain.interpret.InterpretationModel;
import com.moonligh.report.domain.interpret.InterpretationOutputGuard;
import com.moonligh.report.domain.interpret.InterpretationTemplates;
import com.moonligh.report.domain.interpret.InterpretationVersions;
import com.moonligh.report.domain.interpret.ValidationStatus;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.kb.HybridRecall;
import com.moonligh.report.domain.kb.KbChunkStore;
import com.moonligh.report.domain.kb.KbReleaseStore;
import com.moonligh.report.domain.kb.KnowledgeChunk;
import com.moonligh.report.domain.kb.RecallFilter;
import com.moonligh.report.domain.kb.RecallQuery;
import com.moonligh.report.domain.kb.RecallResult;
import com.moonligh.report.domain.parse.ReportParseStore;
import com.moonligh.report.domain.rule.CriticalStatus;
import com.moonligh.report.domain.rule.ReferenceStatus;
import com.moonligh.report.domain.rule.RuleExecutionStore;
import com.moonligh.report.infrastructure.persistence.ReportIndicatorRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;
import com.moonligh.report.infrastructure.persistence.ReportQuestionMapper;
import com.moonligh.report.infrastructure.persistence.ReportQuestionRow;
import com.moonligh.report.infrastructure.persistence.ReportRuleExecutionRow;
import com.moonligh.consult.framework.Ids;

/**
 * 追问：基于已解析结果 + Guard/Validator；不信任前端改数（M-R3）。
 */
@Service
public class ReportQuestionService {

    private static final String EVIDENCE_PREFIX = "evd-";
    private static final int SNIPPET_MAX = 1000;

    private final ReportJobStore jobs;
    private final ReportParseStore parses;
    private final RuleExecutionStore executions;
    private final ReportRuleService rules;
    private final HybridRecall recall;
    private final KbChunkStore kbStore;
    private final KbReleaseStore kbReleaseStore;
    private final InterpretationModel model;
    private final InterpretationOutputGuard guard;
    private final ReportProperties properties;
    private final ReportQuestionMapper questions;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper json = new ObjectMapper();

    public ReportQuestionService(
            ReportJobStore jobs, ReportParseStore parses, RuleExecutionStore executions, ReportRuleService rules,
            HybridRecall recall, KbChunkStore kbStore, KbReleaseStore kbReleaseStore,
            InterpretationModel model, InterpretationOutputGuard guard,
            ReportProperties properties, ReportQuestionMapper questions,
            PlatformTransactionManager transactionManager) {
        this.jobs = jobs;
        this.parses = parses;
        this.executions = executions;
        this.rules = rules;
        this.recall = recall;
        this.kbStore = kbStore;
        this.kbReleaseStore = kbReleaseStore;
        this.model = model;
        this.guard = guard;
        this.properties = properties;
        this.questions = questions;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** code 为 null 表示 200，否则为 4107 等。 */
    public record QuestionView(
            /** 追问响应。 */
            AskQuestionRes data,
            /** 结果码，空表示成功。 */
            Integer code) {
    }

    /** 提交追问。同幂等键回放。模型调用不在事务里。 */
    public QuestionView ask(String accountId, String reportId, String idempotencyKey, AskQuestionReq req) {
        // 幂等键缺失或超长
        if (!StringUtils.hasText(idempotencyKey) || idempotencyKey.length() > 64) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "缺少或非法 Idempotency-Key");
        }
        // 问题不能空
        if (req == null || !StringUtils.hasText(req.question())) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "question 不能为空");
        }
        // 先读库并提交，模型调用不占着事务
        QuestionView replayed = transactionTemplate.execute(
                status -> loadQuestion(accountId, reportId, idempotencyKey, req.question().strip()));
        // 同键已有追问则回放
        if (replayed != null) {
            return replayed;
        }

        // 取当前生效解析
        ReportParseResultRow parse = parses.findActive(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "报告尚无解析结果"));
        // 取该版本规则
        ReportRuleService.RuleView rule = rules.view(reportId, parse.parseVersion())
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_RULE_PENDING_REVIEW, "报告规则尚未执行"));
        // 身份冲突则拒绝追问
        if ("CONFLICT".equals(rule.identityCheck().status())) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_CONFLICT, "报告身份与就诊人冲突，不予追问");
        }
        // 身份缺失则拒绝追问
        if ("MISSING".equals(rule.identityCheck().status())) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_MISSING, "报告缺少身份信息，不予追问");
        }

        // 选出要追问的指标
        List<IndicatorFact> facts = selectFacts(buildFacts(reportId, parse), req);
        // 按指标召回依据
        List<EvidenceItem> kbEvidence = recallEvidence(facts);
        // 没有依据且不允许降级
        if (kbEvidence.isEmpty() && !properties.getInterpretation().isAllowDegraded()) {
            throw new BusinessException(ErrorCode.REPORT_KB_UNAVAILABLE, "知识库无可引用依据，且不允许无依据解读");
        }
        // 没有阻断码才允许正常结论
        boolean normalClaimsAllowed = rule.blockCode() == null;
        // 组装解读上下文
        InterpretationContext ctx = new InterpretationContext(facts, kbEvidence, normalClaimsAllowed);
        // 草稿经输出守卫
        GuardOutcome outcome = guard.guard(model, ctx, properties.getInterpretation().getMaxAttempts());

        // 通过则无阻断码，否则记无效
        Integer code = outcome.overall() == ValidationStatus.VALID
                ? null
                : Integer.valueOf(ErrorCode.REPORT_INTERPRETATION_INVALID.getCode());
        // 仅外发通过 Guard 的块；改数拦截时仍可能有空列表。
        List<DraftBlock> passed = outcome.passed();
        // 准备对外块
        List<InterpretationBlockRes> blocks = new ArrayList<>();
        // 通过的块标成有效
        for (DraftBlock b : passed) {
            blocks.add(new InterpretationBlockRes(
                    b.blockId(), b.claimType().name(), b.text(), b.evidenceIds(), ValidationStatus.VALID.name()));
        }
        // 通过时补免责声明
        if (code == null) {
            blocks.add(new InterpretationBlockRes(
                    "blk_" + Ids.newCompact(), ClaimType.DISCLAIMER.name(),
                    InterpretationTemplates.DISCLAIMER, List.of(), ValidationStatus.VALID.name()));
        }
        // 只带被引用的依据
        List<EvidenceRes> evidence = toEvidenceRes(passed, kbEvidence);
        // 钉住知识、规则和提示词版本
        PinnedVersions pinned = new PinnedVersions(
                pinnedKbVersion(), rule.ruleVersion(), InterpretationVersions.PROMPT_VERSION,
                InterpretationVersions.PARSER_VERSION, InterpretationVersions.SCHEMA_VERSION);
        // 生成回答编号
        String answerId = "ans_" + Ids.newCompact();
        // 组装追问响应
        AskQuestionRes res = new AskQuestionRes(answerId, blocks, evidence, pinned);
        // 组装待入库行
        ReportQuestionRow row = new ReportQuestionRow(
                answerId, reportId, req.question().strip(), focusJson(req), idempotencyKey, write(res), code, null);
        // 短事务写入。模型调用已经结束。
        return transactionTemplate.execute(status -> saveQuestion(reportId, idempotencyKey, row, res, code));
    }

    /** 读取追问所需材料。同键已存在则回放。 */
    private QuestionView loadQuestion(String accountId, String reportId, String idempotencyKey, String question) {
        // 锁住并核对账号
        jobs.lockById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 按幂等键查已有追问
        ReportQuestionRow replay = questions.findByIdempotency(reportId, idempotencyKey);
        // 已有则回放；问题不同则冲突
        if (replay != null) {
            if (!question.equals(replay.question())) {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, "同一 Idempotency-Key 的请求内容不一致");
            }
            return replayOf(replay);
        }
        // 还要生成
        return null;
    }

    /** 写入追问。同键冲突则回放。 */
    private QuestionView saveQuestion(
            String reportId, String idempotencyKey, ReportQuestionRow row, AskQuestionRes res, Integer code) {
        // 模型调用期间可能已有同键写入
        ReportQuestionRow replay = questions.findByIdempotency(reportId, idempotencyKey);
        // 已有则回放
        if (replay != null) {
            return replayOf(replay);
        }
        // 写入追问，同键冲突则回放
        try {
            questions.insert(row);
        } catch (DuplicateKeyException e) {
            // 并发同键则回放
            return replayOf(questions.findByIdempotency(reportId, idempotencyKey));
        }
        return new QuestionView(res, code);
    }

    /** 按已入库响应回放。 */
    private QuestionView replayOf(ReportQuestionRow row) {
        // 读出当时的响应
        try {
            AskQuestionRes res = json.readValue(row.responseJson(), AskQuestionRes.class);
            // 带回响应和结果码
            return new QuestionView(res, row.resultCode());
        } catch (JsonProcessingException e) {
            // 反序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 把追问响应写成 JSON。 */
    private String write(AskQuestionRes res) {
        // 序列化
        try {
            return json.writeValueAsString(res);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 把关注的指标码写成 JSON。 */
    private static String focusJson(AskQuestionReq req) {
        // 没点名则空列表
        List<String> codes = req.focusCanonicalCodes() == null ? List.of() : req.focusCanonicalCodes();
        // 序列化指标码
        try {
            return new ObjectMapper().writeValueAsString(codes);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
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

    /** 点名时只留点名指标，危急指标始终保留。 */
    private static List<IndicatorFact> selectFacts(List<IndicatorFact> all, AskQuestionReq req) {
        // 没点名则空列表
        List<String> focus = req.focusCanonicalCodes() == null ? List.of() : req.focusCanonicalCodes();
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
        // 没有可追问的指标
        if (picked.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "没有可追问的指标");
        }
        // 返回选中的事实
        return picked;
    }

    /** 按指标码召回依据，同一分片只留一次。 */
    private List<EvidenceItem> recallEvidence(List<IndicatorFact> facts) {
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
            // 逐片收依据
            for (KnowledgeChunk c : r.chunks()) {
                // 同一分片只留一次
                if (seen.add(c.chunkId())) {
                    // 摘录最长 1000 字
                    String snippet = c.content().length() > SNIPPET_MAX
                            ? c.content().substring(0, SNIPPET_MAX) : c.content();
                    // 加入依据
                    evidence.add(new EvidenceItem(
                            EVIDENCE_PREFIX + c.chunkId(), c.docId(), c.title(), snippet, c.url(), c.indicatorCode()));
                }
            }
        }
        // 返回依据
        return evidence;
    }

    /** 钉住当前知识库版本。不可用则标明。 */
    private String pinnedKbVersion() {
        // 取当前版本，没有则空版本
        try {
            return kbStore.currentKbVersion(java.time.Instant.now()).orElse(InterpretationVersions.KB_EMPTY);
        } catch (RuntimeException e) {
            // 知识库不可用
            return InterpretationVersions.KB_UNAVAILABLE;
        }
    }

    /** 只返回被块引用的依据，并标出是否已撤回。 */
    private List<EvidenceRes> toEvidenceRes(List<DraftBlock> blocks, List<EvidenceItem> pool) {
        // 收集被引用的依据编号
        Set<String> cited = new LinkedHashSet<>();
        // 按块汇总引用
        blocks.forEach(b -> cited.addAll(b.evidenceIds()));
        // 按引用顺序收集
        List<EvidenceRes> out = new ArrayList<>();
        // 逐个对上依据池
        for (String id : cited) {
            // 命中则带上是否已撤回
            pool.stream().filter(e -> e.evidenceId().equals(id)).findFirst().ifPresent(e ->
                    out.add(new EvidenceRes(
                            e.evidenceId(), e.docId(), e.title(), e.snippet(), e.url(),
                            kbReleaseStore.isRetired(e.docId()))));
        }
        // 返回被引用的依据
        return out;
    }
}
