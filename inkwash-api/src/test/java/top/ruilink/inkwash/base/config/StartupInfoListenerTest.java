package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.mock.env.MockEnvironment;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * 启动横幅契约：ApplicationReadyEvent 触发时输出端口、profile 与
 * actuator 健康检查地址，方便部署后立刻人工确认。
 */
@DisplayName("StartupInfoListener 启动横幅")
class StartupInfoListenerTest {

    private ListAppender<ILoggingEvent> listAppender;
    private Logger listenerLogger;
    private MockEnvironment env;

    @BeforeEach
    void setUp() {
        listenerLogger = (Logger) LoggerFactory.getLogger(StartupInfoListener.class);
        listAppender = new ListAppender<>();
        listAppender.start();
        listenerLogger.addAppender(listAppender);
        env = new MockEnvironment();
    }

    @AfterEach
    void tearDown() {
        listenerLogger.detachAppender(listAppender);
    }

    @Test
    @DisplayName("ready 事件输出 Inkwash API is ready 与端口/profile/健康地址")
    void onReady_logsBannerWithPortAndHealthUrl() {
        env.setProperty("local.server.port", "9080");
        env.setActiveProfiles("prod");
        var listener = new StartupInfoListener(env);
        var event = new ApplicationReadyEvent(mock(SpringApplication.class), new String[] {},
            mock(org.springframework.context.ConfigurableApplicationContext.class), Duration.ZERO);

        listener.onApplicationEvent(event);

        List<ILoggingEvent> events = listAppender.list;
        assertTrue(events.stream()
            .anyMatch(e -> e.getLevel() == Level.INFO
                && e.getFormattedMessage().contains("Inkwash API is ready")
                && e.getFormattedMessage().contains("9080")
                && e.getFormattedMessage().contains("prod")
                && e.getFormattedMessage().contains("/actuator/health")),
            () -> "应输出含端口与 health 地址的横幅，实际: "
                + events.stream().map(ILoggingEvent::getFormattedMessage).toList());
    }

    @Test
    @DisplayName("未取到端口时回退默认 9080")
    void onReady_portUnset_fallsBackToDefault() {
        var listener = new StartupInfoListener(env);
        var event = mock(ApplicationReadyEvent.class);

        listener.onApplicationEvent(event);

        assertTrue(listAppender.list.stream()
            .anyMatch(e -> e.getFormattedMessage().contains("9080")), "应回退到默认端口 9080");
    }
}
