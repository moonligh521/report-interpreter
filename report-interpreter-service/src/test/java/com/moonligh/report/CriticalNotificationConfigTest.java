package com.moonligh.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.moonligh.report.config.CriticalNotificationConfig;
import com.moonligh.report.config.ReportProperties;
import com.moonligh.report.domain.critical.CriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.FakeCriticalNotificationSender;
import com.moonligh.report.infrastructure.critical.HttpCriticalNotificationSender;

/** 危急 sender-adapter：仅 fake / http；未知值装配失败，禁止回落 Fake。 */
class CriticalNotificationConfigTest {

    @Test
    void defaultAndExplicitFakeSelectFake() {
        assertTrue(select(null) instanceof FakeCriticalNotificationSender);
        assertTrue(select("fake") instanceof FakeCriticalNotificationSender);
        assertTrue(select("FAKE") instanceof FakeCriticalNotificationSender);
    }

    @Test
    void unknownAdapterFailsAtAssembly() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> select("htpt"));
        assertTrue(ex.getMessage().contains("sender-adapter"));
        assertTrue(ex.getMessage().contains("htpt"));
    }

    @Test
    void httpAdapterRequiresBaseUrl() {
        ReportProperties props = props("http");
        CriticalNotificationConfig config = new CriticalNotificationConfig();
        FakeCriticalNotificationSender fake = config.fakeCriticalNotificationSender();
        HttpCriticalNotificationSender http = new HttpCriticalNotificationSender(client(), props);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> config.criticalNotificationSender(props, fake, http));
        assertTrue(ex.getMessage().contains("base-url"));
    }

    @Test
    void httpAdapterSelectsHttpWhenBaseUrlSet() {
        ReportProperties props = props("http");
        props.getCritical().getHttp().setBaseUrl("http://127.0.0.1:9");
        CriticalNotificationSender selected = selectWith(props);
        assertTrue(selected instanceof HttpCriticalNotificationSender);
        assertEquals("http", props.getCritical().getSenderAdapter());
    }

    private static CriticalNotificationSender select(String adapter) {
        ReportProperties props = props(adapter);
        return selectWith(props);
    }

    private static ReportProperties props(String adapter) {
        ReportProperties props = new ReportProperties();
        if (adapter != null) {
            props.getCritical().setSenderAdapter(adapter);
        }
        return props;
    }

    private static CriticalNotificationSender selectWith(ReportProperties props) {
        CriticalNotificationConfig config = new CriticalNotificationConfig();
        FakeCriticalNotificationSender fake = config.fakeCriticalNotificationSender();
        HttpCriticalNotificationSender http = new HttpCriticalNotificationSender(client(), props);
        return config.criticalNotificationSender(props, fake, http);
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
    }
}
