package com.moonligh.report.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.msg.ArchiveOutboxMessage;
import com.moonligh.report.api.req.CompensateReq;
import com.moonligh.report.api.res.ArchiveOutboxRes;
import com.moonligh.report.api.res.CompensateRes;
import com.moonligh.report.api.res.IndicatorDto;
import com.moonligh.report.api.res.SectionDto;
import com.moonligh.report.common.PayloadJson;
import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.domain.archive.ArchiveGate;
import com.moonligh.report.domain.archive.ArchiveOutboxManager;
import com.moonligh.report.domain.archive.ArchiveSender;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.domain.parse.ReportParseStore;
import com.moonligh.report.domain.rule.IdentityStatus;
import com.moonligh.report.infrastructure.archive.FhirHintFactory;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.report.infrastructure.persistence.ReportParseResultRow;

/**
 * 档案 Outbox 的事务边界：解读完成时同事务入队、派发、补偿、内部查询。
 * 与危急通知 Outbox（CriticalNotificationService）完全独立。
 */
@Service
public class ArchiveOutboxService {

    private final ArchiveOutboxManager manager;
    private final ArchiveSender defaultSender;
    private final ReportJobStore jobs;
    private final ReportParseStore parses;
    private final ReportRuleService rules;
    private final IndicatorDtoAssembler assembler;

    public ArchiveOutboxService(
            ArchiveOutboxManager manager, ArchiveSender defaultSender, ReportJobStore jobs, ReportParseStore parses,
            ReportRuleService rules, IndicatorDtoAssembler assembler) {
        this.manager = manager;
        this.defaultSender = defaultSender;
        this.jobs = jobs;
        this.parses = parses;
        this.rules = rules;
        this.assembler = assembler;
    }

    /**
     * 解读落库后、同一事务内调用：门禁放行（MATCHED + 规则未阻断 + 解读完成）才入队，否则什么都不写。
     * eventId 由 interpretationId 派生，重复调用幂等。
     */
    @Transactional
    public Optional<ReportArchiveOutboxRow> enqueueIfAllowed(
            ReportJobRow job, ReportParseResultRow parse, String identityStatus, boolean archiveBlocked,
            String interpretationId, boolean interpretationCompleted) {
        // 按身份、阻断和解读完成做门禁
        ArchiveGate.Decision decision = ArchiveGate.decide(identityStatus, archiveBlocked, interpretationCompleted);
        // 不放行则不入队
        if (decision != ArchiveGate.Decision.ALLOWED) {
            return Optional.empty();
        }
        // 取出该版指标
        List<IndicatorDto> indicators = assembler.forParse(parse.id());
        // 读出章节
        List<SectionDto> sections = StructureJson.read(parse.structureJson()).sections();
        // 没有章节则空列表
        if (sections == null) {
            sections = List.of();
        }
        // 组装档案消息
        ArchiveOutboxMessage message = new ArchiveOutboxMessage(
                eventIdOf(interpretationId), ArchiveOutboxManager.SCHEMA_VERSION, job.reportId(), job.patientId(),
                parse.parseVersion(), interpretationId, indicators, identityStatus,
                parse.reportType(), sections, FhirHintFactory.forIndicators(indicators));
        // 入队，重复调用幂等
        return Optional.of(manager.enqueue(message));
    }

    /** 档案事件 ID：由解读 ID 稳定派生。 */
    public static String eventIdOf(String interpretationId) {
        // 用解读编号稳定派生
        return "arc_" + interpretationId;
    }

    /** 按编号查一条档案出站。 */
    @Transactional(readOnly = true)
    public ArchiveOutboxRes getOutbox(String outboxId) {
        // 出站编号不能空
        if (!StringUtils.hasText(outboxId)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "outboxId 不能为空");
        }
        // 取出出站行
        ReportArchiveOutboxRow row = manager.require(outboxId.strip());
        // 读出载荷
        ArchiveOutboxMessage payload = PayloadJson.read(row.payloadJson(), ArchiveOutboxMessage.class);
        // 返回状态和载荷
        return new ArchiveOutboxRes(
                row.outboxId(), row.reportId(), row.eventId(), row.schemaVersion(), row.status(),
                row.attemptCount(), row.lastErrorCode(), payload);
    }

    /** 以默认通道派发到期档案。领取提交后再发送。 */
    public List<ReportArchiveOutboxRow> dispatchDue(int limit) {
        // 用默认通道派发到期档案
        return dispatchDue(limit, defaultSender);
    }

    /** 用指定通道派发到期档案。发送中超过读超时可被别的实例再领。 */
    public List<ReportArchiveOutboxRow> dispatchDue(int limit, ArchiveSender sender) {
        // 租约用单条读超时
        Instant staleBefore = Instant.now().minusMillis(DispatchBatch.READ_TIMEOUT_MS);
        return manager.dispatchDue(limit, sender, staleBefore);
    }

    /** 定向派发一条档案。 */
    public ReportArchiveOutboxRow dispatch(String outboxId, ArchiveSender sender) {
        // 派发这一条
        return manager.dispatch(outboxId, sender);
    }

    /**
     * 补偿：策略允许时把 DEAD 拉回 PENDING。策略 = 该报告当前生效解析的身份仍为 MATCHED 且规则未阻断归档；
     * force 只放宽 FAILED 的补偿，不能越过身份门禁。
     */
    @Transactional
    public CompensateRes compensate(String jobId, CompensateReq req) {
        // 出站编号不能空
        if (req == null || !StringUtils.hasText(req.outboxId())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "outboxId 不能为空");
        }
        // 报告必须存在
        jobs.findById(jobId).orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 身份和规则仍允许归档才补偿
        requireArchiveAllowed(jobId);
        // 按策略把出站拉回
        ReportArchiveOutboxRow row = manager.compensate(jobId, req.outboxId(), req.force());
        // 返回补偿后的状态
        return new CompensateRes(row.outboxId(), row.status(), row.attemptCount());
    }

    /** 身份冲突、缺失或规则阻断时拒绝补偿。 */
    private void requireArchiveAllowed(String reportId) {
        // 取当前生效解析
        ReportParseResultRow parse = parses.findActive(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_PARSE_FAILED, "报告尚无解析结果"));
        // 取该版本规则
        ReportRuleService.RuleView view = rules.view(reportId, parse.parseVersion())
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_RULE_PENDING_REVIEW, "报告规则尚未执行"));
        // 取出身份状态
        String identity = view.identityCheck().status();
        // 身份冲突
        if (IdentityStatus.CONFLICT.name().equals(identity)) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_CONFLICT, "身份冲突，不得补偿档案");
        }
        // 身份缺失
        if (IdentityStatus.MISSING.name().equals(identity)) {
            throw new BusinessException(ErrorCode.REPORT_IDENTITY_MISSING, "身份缺失，不得补偿档案");
        }
        // 规则仍阻断归档
        if (ArchiveGate.decide(identity, view.archiveBlocked(), true) != ArchiveGate.Decision.ALLOWED) {
            throw new BusinessException(ErrorCode.REPORT_RULE_PENDING_REVIEW, "规则阻断归档，不得补偿档案");
        }
    }
}
