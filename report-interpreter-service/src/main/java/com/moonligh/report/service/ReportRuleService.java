package com.moonligh.report.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.AbnormalHitRes;
import com.moonligh.report.api.res.CriticalCoverageEvidence;
import com.moonligh.report.api.res.CriticalCoverageRes;
import com.moonligh.report.api.res.CriticalHitRes;
import com.moonligh.report.api.res.IdentityCheckRes;
import com.moonligh.report.domain.critical.CriticalDetection;
import com.moonligh.report.domain.critical.CriticalEventStore;
import com.moonligh.report.domain.critical.CriticalNotificationManager;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.parse.ParseResult;
import com.moonligh.report.domain.rule.ApplicabilityResult;
import com.moonligh.report.domain.rule.CoverageStatus;
import com.moonligh.report.domain.rule.CriticalCoverageChecker;
import com.moonligh.report.domain.rule.CriticalCoverageResult;
import com.moonligh.report.domain.rule.CriticalRule;
import com.moonligh.report.domain.rule.CriticalStatus;
import com.moonligh.report.domain.rule.CriticalValueEngine;
import com.moonligh.report.domain.rule.CriticalValueResult;
import com.moonligh.report.domain.rule.IdentifiedIndicator;
import com.moonligh.report.domain.rule.IdentityCheckResult;
import com.moonligh.report.domain.rule.IdentityStatus;
import com.moonligh.report.domain.rule.IndicatorOutcome;
import com.moonligh.report.domain.rule.ClinicalCatalog;
import com.moonligh.report.domain.rule.PatientFacts;
import com.moonligh.report.domain.rule.PatientFactsPort;
import com.moonligh.report.domain.rule.PatientFactsResolution;
import com.moonligh.report.domain.rule.ReferenceRangeEngine;
import com.moonligh.report.domain.rule.ReferenceRangeResult;
import com.moonligh.report.domain.rule.ReferenceStatus;
import com.moonligh.report.domain.rule.ReportIdentityConsistencyChecker;
import com.moonligh.report.domain.rule.RuleContext;
import com.moonligh.report.domain.rule.RuleContextResolver;
import com.moonligh.report.domain.rule.RuleExecutionStore;
import com.moonligh.report.domain.rule.RuleSetVersion;
import com.moonligh.report.domain.rule.RuleSummaryStore;
import com.moonligh.report.domain.rule.SafetyGate;
import com.moonligh.report.domain.rule.SafetyVerdict;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportCriticalEventRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportRuleExecutionRow;
import com.moonligh.report.infrastructure.persistence.ReportRuleSummaryRow;
import com.moonligh.consult.framework.Ids;

/**
 * 规则执行编排：身份 → 覆盖 → RuleContext → 参考区间 / 适用性 / 危急 → 持久化 → 报告状态。
 * 危急事件仅依赖规则表，不依赖 RAG/LLM；任何一步异常都会让整个事务回滚（fail-closed）。
 */
@Service
public class ReportRuleService {

    private final ReportJobStore jobs;
    private final RuleExecutionStore executions;
    private final RuleSummaryStore summaries;
    private final CriticalEventStore events;
    private final CriticalNotificationManager notifications;
    private final ReportIdentityConsistencyChecker identityChecker;
    private final CriticalCoverageChecker coverageChecker;
    private final RuleContextResolver resolver;
    private final ReferenceRangeEngine referenceEngine;
    private final CriticalValueEngine criticalEngine;
    private final SafetyGate gate;
    private final PatientFactsPort patientFacts;
    private final ClinicalCatalog clinicalCatalog;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper json = new ObjectMapper();

    public ReportRuleService(
            ReportJobStore jobs,
            RuleExecutionStore executions,
            RuleSummaryStore summaries,
            CriticalEventStore events,
            CriticalNotificationManager notifications,
            ReportIdentityConsistencyChecker identityChecker,
            CriticalCoverageChecker coverageChecker,
            RuleContextResolver resolver,
            ReferenceRangeEngine referenceEngine,
            CriticalValueEngine criticalEngine,
            SafetyGate gate,
            PatientFactsPort patientFacts,
            ClinicalCatalog clinicalCatalog,
            PlatformTransactionManager transactionManager) {
        this.jobs = jobs;
        this.executions = executions;
        this.summaries = summaries;
        this.events = events;
        this.notifications = notifications;
        this.identityChecker = identityChecker;
        this.coverageChecker = coverageChecker;
        this.resolver = resolver;
        this.referenceEngine = referenceEngine;
        this.criticalEngine = criticalEngine;
        this.gate = gate;
        this.patientFacts = patientFacts;
        this.clinicalCatalog = clinicalCatalog;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** 对某解析版本执行规则，写入快照 / 危急事件 / 汇总，并把报告状态推进到规则出口状态。 */
    public SafetyVerdict run(
            String reportId, int parseVersion, ParseResult parse,
            List<IdentifiedIndicator> indicators, String expectedPatientName) {
        // 取出任务，只为拿到就诊人编号
        ReportJobRow lookedUp = jobs.findById(reportId).orElse(null);
        // 人口学在事务外读取
        PatientFactsResolution factsResolution = previewFacts(lookedUp == null ? null : lookedUp.patientId());
        // 短事务写入规则结果
        return transactionTemplate.execute(status -> apply(
                reportId, parseVersion, parse, indicators, expectedPatientName, factsResolution));
    }

    /** 在事务外读取人口学。 */
    public PatientFactsResolution previewFacts(String patientId) {
        // 向人口学端口取值
        return patientFacts.resolve(patientId, Instant.now());
    }

    /** 用已经取到的人口学写入规则。调用方要处在事务里。 */
    public SafetyVerdict apply(
            String reportId, int parseVersion, ParseResult parse, List<IdentifiedIndicator> indicators,
            String expectedPatientName, PatientFactsResolution factsResolution) {
        // 取当前时间
        Instant now = Instant.now();
        // 核对报告姓名和期望姓名
        IdentityCheckResult identity = identityChecker.check(parse.meta().patientName(), expectedPatientName);
        // 检查危急覆盖是否完整
        CriticalCoverageResult coverage = coverageChecker.check(parse.indicators(), parse.meta());
        // 任务必须已经在这次事务里
        ReportJobRow job = jobs.findById(reportId).orElse(null);
        // 取出事实正文
        PatientFacts facts = factsResolution.facts();
        // 写入规则结果
        return writeRule(reportId, parseVersion, now, identity, coverage, job, factsResolution, facts, indicators);
    }

    /** 把已经取到的人口学写成规则结果。 */
    private SafetyVerdict writeRule(
            String reportId, int parseVersion, Instant now, IdentityCheckResult identity,
            CriticalCoverageResult coverage, ReportJobRow job, PatientFactsResolution factsResolution,
            PatientFacts facts, List<IdentifiedIndicator> indicators) {

        // 收集每条指标的结论
        List<IndicatorOutcome> outcomes = new ArrayList<>();
        // 逐条指标出结论
        for (IdentifiedIndicator ii : indicators) {
            // 计算这一条
            IndicatorOutcome outcome = evaluate(ii, facts);
            // 写入执行快照
            persistExecution(reportId, parseVersion, outcome);
            // 收进本版结论
            outcomes.add(outcome);
        }
        // 汇总安全门禁
        SafetyVerdict verdict = gate.verdict(identity, coverage, outcomes);

        // 身份相符且覆盖完整才可投递
        boolean deliverable = identity.status() == IdentityStatus.MATCHED
                && coverage.status() == CoverageStatus.COMPLETE;
        // 登记危急事件
        registerCriticalEvents(reportId, parseVersion, outcomes, deliverable, now);

        // 写入规则汇总
        summaries.insert(new ReportRuleSummaryRow(
                reportId, parseVersion, RuleSetVersion.CURRENT,
                identity.status().name(), identity.detail(),
                coverage.status().name(), writeEvidence(coverage.evidence()),
                verdict.status().name(), verdict.archiveBlocked(), verdict.safeNormalAllowed(),
                verdict.blockCode(),
                factsResolution.source().name(),
                clinicalCatalog.version(),
                factsResolution.incomplete(),
                null));
        // 仅当状态仍是读到的值时推进到规则出口
        if (job == null || !jobs.updateStatus(reportId, job.status(), verdict.status().name())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "报告状态已被其他实例更新");
        }
        // 返回门禁结论
        return verdict;
    }

    /** 读取某解析版本的规则视图；该版本未执行过规则时为空。 */
    @Transactional(readOnly = true)
    public Optional<RuleView> view(String reportId, int parseVersion) {
        // 组装该版本的规则视图
        return summaries.find(reportId, parseVersion).map(s -> new RuleView(
                new IdentityCheckRes(s.identityStatus(), s.identityDetail()),
                new CriticalCoverageRes(s.coverageStatus(), readEvidence(s.coverageEvidenceJson())),
                abnormals(reportId, parseVersion),
                criticalEvents(reportId),
                s.archiveBlocked(),
                s.safeNormalAllowed(),
                s.blockCode(),
                s.ruleVersion(),
                s.factsSource(),
                s.catalogVersion(),
                s.factsIncomplete()));
    }

    /** 报告的全部危急事件（含通知状态），独立于解读生命周期。 */
    @Transactional(readOnly = true)
    public List<CriticalHitRes> criticalEvents(String reportId) {
        // 收集危急命中
        List<CriticalHitRes> hits = new ArrayList<>();
        // 逐条事件带上通知状态
        for (ReportCriticalEventRow e : events.listEventsByReport(reportId)) {
            // 查这条事件的通知状态
            String notification = events.findOutboxByEvent(e.eventId())
                    .map(CriticalNotificationOutboxRow::notificationStatus)
                    .orElse(null);
            // 加入命中
            hits.add(new CriticalHitRes(
                    e.eventId(), e.canonicalCode(), "CRITICAL_" + e.criticalLevel(), e.eventStatus(), notification));
        }
        // 返回全部危急事件
        return hits;
    }

    // ---- 内部 ----

    /** 算一条指标的适用性、参考区间和危急。 */
    private IndicatorOutcome evaluate(IdentifiedIndicator ii, PatientFacts facts) {
        // 解析规则上下文
        RuleContext ctx = resolver.resolve(ii.indicatorId(), ii.indicator(), facts);
        // 取出该指标的危急规则
        List<CriticalRule> rules = criticalEngine.table().rulesFor(ctx.canonicalCode());
        // 判断适用性
        ApplicabilityResult applicability = gate.applicability(ctx, rules);
        // 算参考区间
        ReferenceRangeResult reference = referenceEngine.evaluate(ctx);
        // 算危急值
        CriticalValueResult critical = criticalEngine.evaluate(ctx, applicability);
        // 汇总这条指标的结论
        return new IndicatorOutcome(ctx, applicability, reference, critical);
    }

    /** 写入一条规则执行快照。 */
    private void persistExecution(String reportId, int parseVersion, IndicatorOutcome o) {
        // 插入执行行
        executions.insert(new ReportRuleExecutionRow(
                "rex_" + Ids.newCompact(),
                reportId, parseVersion, RuleSetVersion.CURRENT,
                o.context().indicatorId(), o.context().canonicalCode(),
                o.reference().ruleId(), o.critical().ruleId(),
                RuleContextJson.write(o.context()),
                o.reference().status().name(), o.critical().code(), o.applicability().status().name(),
                null));
    }

    /** 登记危急事件，并按能否投递入队。 */
    private void registerCriticalEvents(
            String reportId, int parseVersion, List<IndicatorOutcome> outcomes, boolean deliverable, Instant now) {
        // 逐条看危急结论
        for (IndicatorOutcome o : outcomes) {
            // 取出危急结论
            CriticalValueResult c = o.critical();
            // 不是危急就跳过
            if (c.status() != CriticalStatus.CRITICAL) {
                continue;
            }
            // 登记危急并按可投递标记入队
            notifications.register(new CriticalDetection(
                    reportId, parseVersion, o.context().canonicalCode(), c.level().name(),
                    o.context().value().stripTrailingZeros().toPlainString(), now), deliverable);
        }
    }

    /** 列出该版本偏高或偏低的指标。 */
    private List<AbnormalHitRes> abnormals(String reportId, int parseVersion) {
        // 只留本版本的高或低
        return executions.listByReport(reportId).stream()
                .filter(r -> r.parseVersion() == parseVersion)
                .filter(r -> ReferenceStatus.HIGH.name().equals(r.referenceResult())
                        || ReferenceStatus.LOW.name().equals(r.referenceResult()))
                .map(r -> new AbnormalHitRes(r.canonicalCode(), r.referenceResult(), r.referenceRuleId(), r.ruleVersion()))
                .toList();
    }

    /** 把覆盖证据写成 JSON。 */
    private String writeEvidence(CriticalCoverageEvidence evidence) {
        // 序列化证据
        try {
            return json.writeValueAsString(evidence);
        } catch (JsonProcessingException e) {
            // 序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 把覆盖证据 JSON 读回来。 */
    private CriticalCoverageEvidence readEvidence(String text) {
        // 反序列化证据
        try {
            return json.readValue(text, CriticalCoverageEvidence.class);
        } catch (JsonProcessingException e) {
            // 反序列化失败
            throw new IllegalStateException(e);
        }
    }

    /** 规则视图（服务层强类型对象）。 */
    public record RuleView(
            /** 身份核对。 */
            IdentityCheckRes identityCheck,
            /** 危急覆盖。 */
            CriticalCoverageRes criticalCoverage,
            /** 异常项。 */
            List<AbnormalHitRes> abnormals,
            /** 危急命中。 */
            List<CriticalHitRes> criticalHits,
            /** 是否阻断归档。 */
            boolean archiveBlocked,
            /** 是否允许正常结论。 */
            boolean safeNormalAllowed,
            /** 阻断码。 */
            Integer blockCode,
            /** 规则版本。 */
            String ruleVersion,
            /** 事实来源。 */
            String factsSource,
            /** 目录版本。 */
            String catalogVersion,
            /** 事实是否不完整。 */
            boolean factsIncomplete) {
    }
}
