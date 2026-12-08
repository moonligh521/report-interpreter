package com.moonligh.report.infrastructure.ops;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.service.ArchiveOutboxService;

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

    @Scheduled(fixedDelayString = "${report.ops.archive-dispatch.fixed-delay-ms:30000}")
    public void pollArchive() {
        ReportProperties.Ops.Dispatch config = properties.getOps().getArchiveDispatch();
        if (!config.isEnabled()) {
            return;
        }
        try {
            observer.observeArchive(archive.dispatchDue(clamp(config.getLimit())));
        } catch (RuntimeException exception) {
            LOG.error("archive outbox schedule failed", exception);
        }
    }

    private static int clamp(int limit) {
        return Math.max(1, Math.min(200, limit));
    }
}
