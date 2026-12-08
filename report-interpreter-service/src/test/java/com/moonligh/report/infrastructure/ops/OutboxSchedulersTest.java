package com.moonligh.report.infrastructure.ops;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;

import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.service.ArchiveOutboxService;
import com.moonligh.report.service.CriticalNotificationService;

class OutboxSchedulersTest {

    @Test
    void disabledDispatchersDoNotCallServices() {
        ReportProperties properties = new ReportProperties();
        CriticalNotificationService critical = mock(CriticalNotificationService.class);
        ArchiveOutboxService archive = mock(ArchiveOutboxService.class);

        new CriticalOutboxScheduler(critical, properties).pollCritical();
        new ArchiveOutboxScheduler(archive, properties).pollArchive();

        verifyNoInteractions(critical, archive);
    }

    @Test
    void criticalDispatcherClampsLimitToOne() {
        ReportProperties properties = new ReportProperties();
        properties.getOps().getCriticalDispatch().setEnabled(true);
        properties.getOps().getCriticalDispatch().setLimit(0);
        CriticalNotificationService critical = mock(CriticalNotificationService.class);

        new CriticalOutboxScheduler(critical, properties).pollCritical();

        verify(critical).dispatchDue(any(), eq(1));
    }

    @Test
    void archiveDispatcherClampsLimitToTwoHundred() {
        ReportProperties properties = new ReportProperties();
        properties.getOps().getArchiveDispatch().setEnabled(true);
        properties.getOps().getArchiveDispatch().setLimit(201);
        ArchiveOutboxService archive = mock(ArchiveOutboxService.class);

        new ArchiveOutboxScheduler(archive, properties).pollArchive();

        verify(archive).dispatchDue(200);
    }

    @Test
    void schedulerFailureDoesNotEscapePollingMethod() {
        ReportProperties properties = new ReportProperties();
        properties.getOps().getCriticalDispatch().setEnabled(true);
        CriticalNotificationService critical = mock(CriticalNotificationService.class);
        doThrow(new IllegalStateException("downstream unavailable"))
                .when(critical).dispatchDue(any(), eq(100));

        assertDoesNotThrow(() -> new CriticalOutboxScheduler(critical, properties).pollCritical());
    }
}
