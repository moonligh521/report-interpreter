package com.moonligh.report.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.moonligh.consult.framework.BusinessException;
import com.moonligh.consult.framework.ErrorCode;
import com.moonligh.report.api.res.ReportEventPayload;
import com.moonligh.report.api.res.ReportEventType;
import com.moonligh.report.api.res.ReportEventsRes;
import com.moonligh.report.api.res.ReportSseEventRes;
import com.moonligh.report.common.PayloadJson;
import com.moonligh.report.domain.event.ReportEventStore;
import com.moonligh.report.domain.event.StaleEpochException;
import com.moonligh.report.domain.job.ReportJobStore;
import com.moonligh.report.infrastructure.persistence.ReportEventRow;
import com.moonligh.report.infrastructure.persistence.ReportJobRow;
import com.moonligh.consult.framework.Ids;

/**
 * 重要事件落库与回放：库为准、序号唯一、旧阶段拒绝写入，回放重新鉴权，日志只记报告号、序号和类型。
 */
@Service
public class ReportEventService {

    private final ReportEventStore events;
    private final ReportJobStore jobs;
    private final ReportLifecycleService lifecycle;

    public ReportEventService(ReportEventStore events, ReportJobStore jobs, ReportLifecycleService lifecycle) {
        this.events = events;
        this.jobs = jobs;
        this.lifecycle = lifecycle;
    }

    /**
     * 在调用方事务内按序追加事件，返回已落库的事件。会锁 job 行以串行化序号分配；
     * epoch 与任务当前 epoch 不一致 → {@link StaleEpochException}，一条都不写。
     */
    @Transactional
    public List<ReportSseEventRes> append(String reportId, long epoch, List<ReportEventPayload> payloads) {
        // 锁住任务再分配序号
        ReportJobRow job = jobs.lockById(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
        // 旧阶段一条都不写
        if (epoch != job.epoch()) {
            throw new StaleEpochException(epoch, job.epoch());
        }
        // 取当前最大序号
        long sequence = events.maxSequence(reportId);
        // 收集已落库事件
        List<ReportSseEventRes> saved = new ArrayList<>();
        // 按入参顺序逐条追加
        for (ReportEventPayload payload : payloads) {
            // 序号加一
            sequence++;
            // 生成事件编号
            String eventId = "evt_" + Ids.newCompact();
            // 写入事件
            events.insert(new ReportEventRow(
                    eventId, reportId, reportId, sequence, payload.type().name(), epoch,
                    PayloadJson.write(payload), null));
            // 记下已写入的事件
            saved.add(new ReportSseEventRes(
                    eventId, reportId, sequence, payload.type(), null, payload));
        }
        // 返回本次落库的事件
        return saved;
    }

    /**
     * 回放 lastEventId 之后的已落库事件（当前 epoch）。lastEventId 可为空 / 序号 / eventId；
     * 不认识的 ID 视为从头回放（客户端按 eventId 去重）。
     */
    @Transactional(readOnly = true)
    public List<ReportSseEventRes> replay(String accountId, String reportId, String lastEventId) {
        // 重新核对账号
        ReportJobRow job = ownedJob(accountId, reportId);
        // 解析上次事件对应的序号
        long after = resolveAfter(reportId, lastEventId);
        // 回放当前阶段该序号之后的事件
        return events.listAfterSequence(reportId, after, job.epoch()).stream().map(ReportEventService::toRes).toList();
    }

    /** GET /events：当前 epoch 全部事件 + 三条生命周期。 */
    @Transactional(readOnly = true)
    public ReportEventsRes list(String accountId, String reportId) {
        // 从头回放当前阶段
        List<ReportSseEventRes> list = replay(accountId, reportId, null);
        // 带上三条生命周期
        return new ReportEventsRes(reportId, list, lifecycle.of(reportId));
    }

    /** 核对报告属于当前账号。 */
    private ReportJobRow ownedJob(String accountId, String reportId) {
        // 不属于则拒绝
        return jobs.findById(reportId)
                .filter(j -> j.accountId().equals(accountId))
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "找不到该报告任务"));
    }

    /** 把上次事件标识换成序号。认不出则从头。 */
    private long resolveAfter(String reportId, String lastEventId) {
        // 没传则从头
        if (!StringUtils.hasText(lastEventId)) {
            return 0L;
        }
        // 去掉首尾空白
        String id = lastEventId.strip();
        // 纯数字且不超长则当序号
        if (id.chars().allMatch(Character::isDigit) && id.length() <= 18) {
            return Long.parseLong(id);
        }
        // 按事件编号查找
        Optional<ReportEventRow> found = events.findByEventId(reportId, id);
        // 找不到则从头
        return found.map(ReportEventRow::sequence).orElse(0L);
    }

    /** 把事件行转成回放对象。 */
    private static ReportSseEventRes toRes(ReportEventRow row) {
        // 读出类型、时间和载荷
        return new ReportSseEventRes(
                row.eventId(), row.reportId(), row.sequence(), ReportEventType.valueOf(row.eventType()),
                row.createdAt() == null ? null : row.createdAt().toString(),
                PayloadJson.read(row.payloadJson(), ReportEventPayload.class));
    }
}
