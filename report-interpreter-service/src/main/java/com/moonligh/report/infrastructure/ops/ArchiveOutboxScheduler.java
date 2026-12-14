package com.moonligh.report.infrastructure.ops;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.moonligh.report.config.DispatchBatch;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.service.ArchiveOutboxService;
import com.xxl.job.core.handler.annotation.XxlJob;

/** 由调度中心派发到期档案。 */
@Component
public class ArchiveOutboxScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(ArchiveOutboxScheduler.class);

    private final ArchiveOutboxService archive;
    private final ReportProperties properties;
    private final OutboxDispatchObserver observer;

    public ArchiveOutboxScheduler(
            ArchiveOutboxService archive,
            ReportProperties properties,
            OutboxDispatchObserver observer) {
        this.archive = archive;
        this.properties = properties;
        this.observer = observer;
    }

    /** 调度中心触发时派发一批档案。 */
    @XxlJob("archiveOutboxJob")
    public void pollArchive() {
        // 读取档案派发配置
        ReportProperties.Ops.Dispatch config = properties.getOps().getArchiveDispatch();
        // 失败记日志后交给调度中心重试
        try {
            // 派发到期档案并观察结果
            observer.observeArchive(archive.dispatchDue(DispatchBatch.clamp(config.getLimit())));
        } catch (RuntimeException exception) {
            // 记下调度失败
            LOG.error("archive outbox schedule failed", exception);
            // 抛回给调度中心
            throw exception;
        }
    }
}
