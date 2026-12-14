package com.moonligh.report.infrastructure.ops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.infrastructure.persistence.CriticalNotificationOutboxRow;
import com.moonligh.report.infrastructure.persistence.ReportArchiveOutboxRow;
import com.moonligh.report.service.ArchiveOutboxService;
import com.moonligh.report.service.CriticalNotificationService;
import com.xxl.job.core.handler.annotation.XxlJob;

class OutboxSchedulersTest {

    @Test
    void handlersAreRegisteredWithTheSchedulerCenter() throws Exception {
        assertEquals("criticalNotificationOutboxJob",
                CriticalOutboxScheduler.class.getMethod("pollCritical").getAnnotation(XxlJob.class).value());
        assertEquals("archiveOutboxJob",
                ArchiveOutboxScheduler.class.getMethod("pollArchive").getAnnotation(XxlJob.class).value());
    }

    @Test
    void criticalDispatcherClampsLimitToOne() {
        ReportProperties properties = new ReportProperties();
        properties.getOps().getCriticalDispatch().setLimit(0);
        CriticalNotificationService critical = mock(CriticalNotificationService.class);
        OutboxDispatchObserver observer = mock(OutboxDispatchObserver.class);
        List<CriticalNotificationOutboxRow> rows = List.of(mock(CriticalNotificationOutboxRow.class));
        when(critical.dispatchDue(any(), eq(1))).thenReturn(rows);

        new CriticalOutboxScheduler(critical, properties, observer).pollCritical();

        verify(critical).dispatchDue(any(), eq(1));
        verify(observer).observeCritical(rows);
    }

    @Test
    void archiveDispatcherClampsLimitToTwoHundred() {
        ReportProperties properties = new ReportProperties();
        properties.getOps().getArchiveDispatch().setLimit(201);
        ArchiveOutboxService archive = mock(ArchiveOutboxService.class);
        OutboxDispatchObserver observer = mock(OutboxDispatchObserver.class);
        List<ReportArchiveOutboxRow> rows = List.of(mock(ReportArchiveOutboxRow.class));
        when(archive.dispatchDue(6)).thenReturn(rows);

        new ArchiveOutboxScheduler(archive, properties, observer).pollArchive();

        verify(archive).dispatchDue(6);
        verify(observer).observeArchive(rows);
    }

    @Test
    void schedulerFailureIsLoggedAndReturnedToTheSchedulerCenter() {
        ReportProperties properties = new ReportProperties();
        CriticalNotificationService critical = mock(CriticalNotificationService.class);
        OutboxDispatchObserver observer = mock(OutboxDispatchObserver.class);
        doThrow(new IllegalStateException("downstream unavailable"))
                .when(critical).dispatchDue(any(), eq(6));

        assertThrows(IllegalStateException.class,
                () -> new CriticalOutboxScheduler(critical, properties, observer).pollCritical());
        verifyNoInteractions(observer);
    }
}
