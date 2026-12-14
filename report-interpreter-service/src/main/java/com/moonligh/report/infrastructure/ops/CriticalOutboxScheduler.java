package com.moonligh.report.infrastructure.ops;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.service.CriticalNotificationService;
import com.xxl.job.core.handler.annotation.XxlJob;

/** 由调度中心派发到期危急通知。 */
@Component
public class CriticalOutboxScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(CriticalOutboxScheduler.class);

    private final CriticalNotificationService critical;
    private final ReportProperties properties;
    private final OutboxDispatchObserver observer;

    public CriticalOutboxScheduler(
            CriticalNotificationService critical,
            ReportProperties properties,
            OutboxDispatchObserver observer) {
        this.critical = critical;
        this.properties = properties;
        this.observer = observer;
    }

    /** 调度中心触发时派发一批危急通知。 */
    @XxlJob("criticalNotificationOutboxJob")
    public void pollCritical() {
        // 读取危急派发配置
        ReportProperties.Ops.Dispatch config = properties.getOps().getCriticalDispatch();
        // 失败记日志后交给调度中心重试
        try {
            // 派发到期通知并观察结果
            observer.observeCritical(
                    critical.dispatchDue(Instant.now(), DispatchBatch.clamp(config.getLimit())));
        } catch (RuntimeException exception) {
            // 记下调度失败
            LOG.error("critical outbox schedule failed", exception);
            // 抛回给调度中心
            throw exception;
        }
    }
}
