package top.ruilink.inkwash.security.adapter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.security.api.view.CaptchaView;
import top.ruilink.inkwash.security.guard.CorsProperties;
import top.ruilink.inkwash.security.guard.OriginCheckService;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.oauth2.QrLoginProperties;
import top.ruilink.inkwash.security.service.QrEventBroadcaster;
import top.ruilink.inkwash.security.service.VerifyCodeStore;
import top.ruilink.inkwash.security.service.impl.CaptchaServiceImpl;

/**
 * QR login SSE subscription and confirmation delivery unit tests. The emitter
 * map and the {@code createQrEmitter} seam live in the adapter; QR state still
 * comes from {@link CaptchaServiceImpl}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class QrEventSinkAdapterTest {

    private static final String WEB_URL = "http://localhost:3001/qr-login";

    private InMemoryCacheService cache;
    private CredentialProperties credentialProperties;
    private CaptchaServiceImpl captchaService;
    private QrEventSinkAdapter sink;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCacheService();
        credentialProperties = new CredentialProperties();
        captchaService = newCaptchaService();
        sink = newSink(noBroadcaster());
    }

    private CaptchaServiceImpl newCaptchaService() {
        QrLoginProperties qrLoginProperties = new QrLoginProperties();
        qrLoginProperties.setWebUrl(WEB_URL);
        qrLoginProperties.setAllowedOrigins("http://192.168.1.10:3001");
        OriginCheckService originCheckService = new OriginCheckService(qrLoginProperties, new CorsProperties());
        return new CaptchaServiceImpl(credentialProperties, qrLoginProperties, originCheckService,
            new VerifyCodeStore(cache), cache);
    }

    private QrEventSinkAdapter newSink(ObjectProvider<QrEventBroadcaster> broadcaster) {
        return new QrEventSinkAdapter(captchaService, new QrTicketService(cache), credentialProperties, broadcaster) {
            @Override
            SseEmitter createQrEmitter(long timeoutMillis) {
                return new RecordingSseEmitter(timeoutMillis);
            }
        };
    }

    private static ObjectProvider<QrEventBroadcaster> noBroadcaster() {
        return new DefaultListableBeanFactory().getBeanProvider(QrEventBroadcaster.class);
    }

    private static ObjectProvider<QrEventBroadcaster> providerOf(QrEventBroadcaster broadcaster) {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("qrEventBroadcaster", broadcaster);
        return factory.getBeanProvider(QrEventBroadcaster.class);
    }

    private static ObjectProvider<QrEventBroadcaster> failingBroadcaster() {
        return providerOf(new QrEventBroadcaster() {
            @Override
            public void publishConfirmed(String qrCodeId) {
                throw new IllegalStateException("redis down");
            }
        });
    }

    @Test
    @DisplayName("qrPayload confirmed carries status and ticket")
    void qrPayload_Confirmed_CarriesStatusAndTicket() {
        Map<String, Object> payload = sink.qrPayload("CONFIRMED", "ticket-abc");

        assertEquals("CONFIRMED", payload.get("status"));
        assertEquals("ticket-abc", payload.get("ticket"));
        assertNull(payload.get("token"));
    }

    @Test
    @DisplayName("qrPayload expired carries status only")
    void qrPayload_Expired_CarriesStatusOnly() {
        Map<String, Object> payload = sink.qrPayload("EXPIRED", null);

        assertEquals("EXPIRED", payload.get("status"));
        assertNull(payload.get("ticket"));
    }

    @Test
    @DisplayName("publish without subscriber is a no-op")
    void publish_WithoutSubscriber_NoOp() {
        String id = captchaService.generateQrCode("web", null).getCaptchaId();
        captchaService.setQrToken(id, "access:refresh");

        assertDoesNotThrow(() -> sink.publishQrConfirmed(id));
    }

    @Test
    @DisplayName("subscribe for a valid qr keeps the emitter open")
    void subscribe_ValidQr_KeepsEmitterOpen() {
        CaptchaView view = captchaService.generateQrCode("web", null);

        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode(view.getCaptchaId(),
            view.getSseToken());

        assertTrue(emitter.sent.isEmpty());
        assertFalse(emitter.completed);
    }

    @Test
    @DisplayName("subscribe for an already confirmed qr sends CONFIRMED and completes")
    void subscribe_AlreadyConfirmed_SendsEventAndCompletes() {
        CaptchaView view = captchaService.generateQrCode("web", null);
        captchaService.setQrToken(view.getCaptchaId(), "access:refresh");

        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode(view.getCaptchaId(),
            view.getSseToken());

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("CONFIRMED")));
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("ticket")));
        assertTrue(emitter.sent.stream().noneMatch(o -> o.toString().contains("access:refresh")),
            "CONFIRMED event must never carry the credential");
    }

    @Test
    @DisplayName("subscribe for an unknown qr sends EXPIRED and completes")
    void subscribe_UnknownQr_SendsExpiredAndCompletes() {
        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode("no-such-id", "sse-token");

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("EXPIRED")));
    }

    @Test
    @DisplayName("subscribe with a wrong sseToken never exposes a token")
    void subscribe_WrongSseToken_DoesNotExposeToken() {
        CaptchaView view = captchaService.generateQrCode("web", null);
        captchaService.setQrToken(view.getCaptchaId(), "access:refresh");

        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode(view.getCaptchaId(), "wrong-token");

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.isEmpty());
    }

    @Test
    @DisplayName("subscribe without an sseToken never exposes a token")
    void subscribe_MissingSseToken_DoesNotExposeToken() {
        CaptchaView view = captchaService.generateQrCode("web", null);
        captchaService.setQrToken(view.getCaptchaId(), "access:refresh");

        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode(view.getCaptchaId(), null);

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.isEmpty());
    }

    @Test
    @DisplayName("publish pushes CONFIRMED and completes a pending subscription")
    void publish_CompletesPendingSubscription() {
        CaptchaView view = captchaService.generateQrCode("web", null);
        String id = view.getCaptchaId();
        RecordingSseEmitter emitter = (RecordingSseEmitter) sink.subscribeQrCode(id, view.getSseToken());

        captchaService.setQrToken(id, "access:refresh");
        sink.publishQrConfirmed(id);

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("CONFIRMED")));
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("ticket")));
        assertTrue(emitter.sent.stream().noneMatch(o -> o.toString().contains("access:refresh")),
            "CONFIRMED event must never carry the credential");
    }

    @Test
    @DisplayName("re-subscribe completes the previous emitter for the same id")
    void resubscribe_CompletesPreviousEmitter() {
        CaptchaView view = captchaService.generateQrCode("web", null);
        String id = view.getCaptchaId();
        RecordingSseEmitter first = (RecordingSseEmitter) sink.subscribeQrCode(id, view.getSseToken());

        sink.subscribeQrCode(id, view.getSseToken());

        assertTrue(first.completed);
    }

    @Test
    @DisplayName("集群模式只广播确认事件，持有 SSE 的实例收到回调后才推送")
    void publish_withBroadcaster_fansOutToHoldingInstance() {
        RecordingBroadcaster broadcaster = new RecordingBroadcaster();
        QrEventSinkAdapter clustered = newSink(providerOf(broadcaster));
        CaptchaView view = captchaService.generateQrCode("web", null);
        RecordingSseEmitter emitter = (RecordingSseEmitter) clustered.subscribeQrCode(view.getCaptchaId(),
            view.getSseToken());
        captchaService.setQrToken(view.getCaptchaId(), "access:refresh");

        clustered.publishQrConfirmed(view.getCaptchaId());

        assertEquals(List.of(view.getCaptchaId()), broadcaster.published);
        assertFalse(emitter.completed, "发布节点只广播，不直接投递");

        // Simulates the Redis subscription delivering back on this instance.
        clustered.deliverConfirmed(view.getCaptchaId());

        assertTrue(emitter.completed);
        assertTrue(emitter.sent.stream().anyMatch(o -> o.toString().contains("CONFIRMED")));
        assertTrue(emitter.sent.stream().noneMatch(o -> o.toString().contains("access:refresh")));
    }

    @Test
    @DisplayName("广播失败时回退到本实例投递")
    void publish_whenBroadcastFails_fallsBackToLocal() {
        QrEventSinkAdapter clustered = newSink(failingBroadcaster());
        CaptchaView view = captchaService.generateQrCode("web", null);
        RecordingSseEmitter emitter = (RecordingSseEmitter) clustered.subscribeQrCode(view.getCaptchaId(),
            view.getSseToken());
        captchaService.setQrToken(view.getCaptchaId(), "access:refresh");

        clustered.publishQrConfirmed(view.getCaptchaId());

        assertTrue(emitter.completed);
    }

    private static final class RecordingBroadcaster implements QrEventBroadcaster {

        private final List<String> published = new ArrayList<>();

        @Override
        public void publishConfirmed(String qrCodeId) {
            published.add(qrCodeId);
        }
    }

    private static final class RecordingSseEmitter extends SseEmitter {

        final List<Object> sent = new ArrayList<>();
        boolean completed;

        RecordingSseEmitter(long timeout) {
            super(timeout);
        }

        @Override
        public void send(SseEmitter.SseEventBuilder builder) {
            builder.build().forEach(d -> sent.add(d.getData()));
        }

        @Override
        public void complete() {
            completed = true;
        }
    }
}
