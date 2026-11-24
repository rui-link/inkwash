package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.base.consts.AuthConsts;
import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.security.api.view.CaptchaView;
import top.ruilink.inkwash.security.guard.CorsProperties;
import top.ruilink.inkwash.security.guard.OriginCheckService;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.oauth2.QrLoginProperties;
import top.ruilink.inkwash.security.service.VerifyCodeStore;

/**
 * QR login code generation and URL origin rules unit tests. SSE delivery lives
 * in {@code QrEventSinkAdapterTest}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class CaptchaServiceImplTest {

    private static final String WEB_URL = "http://localhost:3001/qr-login";

    private InMemoryCacheService cache;
    private CaptchaServiceImpl service;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCacheService();
        service = newService(cache);
    }

    private CaptchaServiceImpl newService(InMemoryCacheService sharedCache) {
        CredentialProperties credentialConfig = new CredentialProperties();
        QrLoginProperties qrLoginConfig = new QrLoginProperties();
        qrLoginConfig.setWebUrl(WEB_URL);
        qrLoginConfig.setAllowedOrigins("http://192.168.1.10:3001");
        OriginCheckService originCheckService = new OriginCheckService(qrLoginConfig, new CorsProperties());
        return new CaptchaServiceImpl(credentialConfig, qrLoginConfig, originCheckService,
            new VerifyCodeStore(sharedCache), sharedCache);
    }

    private String buildQrLoginUrl(String client, String origin, String qrCodeId) throws Exception {
        java.lang.reflect.Method m = CaptchaServiceImpl.class.getDeclaredMethod("buildQrLoginUrl", String.class,
            String.class, String.class);
        m.setAccessible(true);
        return (String) m.invoke(service, client, origin, qrCodeId);
    }

    private String decodeQrContent(CaptchaView view) throws Exception {
        String base64 = view.getCaptchaImage().substring("data:image/png;base64,".length());
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        MultiFormatReader reader = new MultiFormatReader();
        reader.setHints(Map.of(DecodeHintType.TRY_HARDER, Boolean.TRUE, DecodeHintType.PURE_BARCODE, Boolean.TRUE));
        Result result = reader.decode(bitmap);
        return result.getText();
    }

    @Test
    @DisplayName("generateCaptcha 返回的视图不包含验证码值")
    void generateCaptcha_DoesNotLeakAnswer() {
        CaptchaView view = service.generateCaptcha();

        assertNotNull(view.getCaptchaId());
        assertNotNull(view.getCaptchaImage());

        JsonNode tree = new JsonMapper().valueToTree(view);
        List<String> fields = new ArrayList<>(tree.propertyNames());
        assertEquals(2, fields.size());
        assertTrue(fields.contains("captchaId"));
        assertTrue(fields.contains("captchaImage"));
        assertFalse(fields.contains("captchaKey"));
        assertFalse(fields.contains("captchaValue"));
        assertFalse(fields.contains("answer"));
    }

    @Test
    @DisplayName("web client encodes web confirm url with qrCodeId")
    void qrContent_WebClient() throws Exception {
        CaptchaView view = service.generateQrCode("web", null);
        String expected = WEB_URL + "?qrCodeId=" + view.getCaptchaId();
        assertEquals(expected, decodeQrContent(view));
    }

    @Test
    @DisplayName("admin client encodes web confirm url with qrCodeId")
    void qrContent_AdminClient() throws Exception {
        CaptchaView view = service.generateQrCode("admin", null);
        String expected = WEB_URL + "?qrCodeId=" + view.getCaptchaId();
        assertEquals(expected, decodeQrContent(view));
    }

    @Test
    @DisplayName("null client defaults to web url")
    void qrContent_NullClient_DefaultsToWeb() throws Exception {
        CaptchaView view = service.generateQrCode(null, null);
        assertTrue(decodeQrContent(view).startsWith(WEB_URL));
    }

    @Test
    @DisplayName("unknown client defaults to web url")
    void qrContent_UnknownClient_DefaultsToWeb() throws Exception {
        CaptchaView view = service.generateQrCode("desktop", null);
        assertTrue(decodeQrContent(view).startsWith(WEB_URL));
    }

    @Test
    @DisplayName("custom origin overrides default for web client when in allowlist")
    void qrContent_CustomOrigin_Web() throws Exception {
        CaptchaView view = service.generateQrCode("web", "http://192.168.1.10:3001/");
        String expected = "http://192.168.1.10:3001/qr-login?qrCodeId=" + view.getCaptchaId();
        assertEquals(expected, decodeQrContent(view));
    }

    @Test
    @DisplayName("admin client ignores origin and uses web url")
    void qrContent_CustomOrigin_Admin() throws Exception {
        CaptchaView view = service.generateQrCode("admin", "https://inkwash.example.com");
        String expected = WEB_URL + "?qrCodeId=" + view.getCaptchaId();
        assertEquals(expected, decodeQrContent(view));
    }

    @Test
    @DisplayName("non-http origin falls back to configured url")
    void qrContent_InvalidOrigin_FallsBackToDefault() throws Exception {
        CaptchaView view = service.generateQrCode("web", "ftp://evil.com");
        assertTrue(decodeQrContent(view).startsWith(WEB_URL));
    }

    @Test
    @DisplayName("qrCodeId is a uuid")
    void qrCodeId_IsUuid() {
        CaptchaView view = service.generateQrCode("web", null);
        UUID.fromString(view.getCaptchaId());
    }

    @Test
    @DisplayName("generateQrCode returns a distinct sseToken that is not embedded in the qr content")
    void generateQrCode_ReturnsSseToken_NotInQrContent() throws Exception {
        CaptchaView view = service.generateQrCode("web", null);

        assertNotNull(view.getSseToken());
        assertFalse(view.getSseToken().isEmpty());
        assertNotEquals(view.getCaptchaId(), view.getSseToken());
        assertFalse(decodeQrContent(view).contains(view.getSseToken()));
    }

    @Test
    @DisplayName("sseToken is verified only against the bound qr entry")
    void checkSseToken_MatchesBoundToken() {
        CaptchaView view = service.generateQrCode("web", null);

        assertTrue(service.checkSseToken(view.getCaptchaId(), view.getSseToken()));
        assertFalse(service.checkSseToken(view.getCaptchaId(), "wrong-token"));
        assertFalse(service.checkSseToken(view.getCaptchaId(), null));
        assertFalse(service.checkSseToken("no-such-id", view.getSseToken()));
    }

    @Test
    @DisplayName("admin 客户端固定使用配置 webUrl，忽略上报来源")
    void adminClient_usesConfiguredWebUrl() throws Exception {
        assertEquals("http://localhost:3001/qr-login?qrCodeId=abc",
            buildQrLoginUrl("admin", "https://evil.example.com", "abc"));
    }

    @Test
    @DisplayName("web 客户端上报白名单来源时使用上报来源")
    void webClientAllowedOrigin_usesReportedOrigin() throws Exception {
        assertEquals("http://192.168.1.10:3001/qr-login?qrCodeId=abc",
            buildQrLoginUrl("web", "http://192.168.1.10:3001/", "abc"));
    }

    @Test
    @DisplayName("web 客户端非白名单来源回退到配置 webUrl")
    void webClientDisallowedOrigin_fallsBack() throws Exception {
        assertEquals("http://localhost:3001/qr-login?qrCodeId=abc",
            buildQrLoginUrl("web", "https://evil.example.com", "abc"));
    }

    @Test
    @DisplayName("web 客户端空来源回退到配置 webUrl")
    void webClientNullOrigin_fallsBack() throws Exception {
        assertEquals("http://localhost:3001/qr-login?qrCodeId=abc", buildQrLoginUrl("web", null, "abc"));
    }

    @Test
    @DisplayName("实例 A 签发的图形验证码，实例 B 可校验（多实例验收）")
    void captchaIssuedOnOneInstance_verifiesOnAnother() {
        cache.put(AuthConsts.CAPTCHA_PREFIX + "captcha-1", new CaptchaServiceImpl.CaptchaEntry("AbCd"),
            Duration.ofMinutes(5));
        CaptchaServiceImpl instanceB = newService(cache);

        assertTrue(instanceB.verifyCaptcha("captcha-1", "abcd"));
        assertFalse(instanceB.verifyCaptcha("captcha-1", "abcd"), "验证码一次性消费");
    }

    @Test
    @DisplayName("实例 A 生成二维码并确认，实例 B 轮询到 confirmed（多实例验收）")
    void qrStateIssuedOnOneInstance_visibleOnAnother() {
        CaptchaServiceImpl instanceA = newService(cache);
        CaptchaServiceImpl instanceB = newService(cache);
        String qrCodeId = instanceA.generateQrCode("web", null).getCaptchaId();

        assertTrue(instanceB.isQrCodeValid(qrCodeId));
        assertFalse(instanceB.checkQrCodeStatus(qrCodeId));

        instanceA.confirmQrCode(qrCodeId, 1L);
        instanceA.setQrToken(qrCodeId, "access:refresh");

        assertTrue(instanceB.checkQrCodeStatus(qrCodeId));
        assertEquals("access:refresh", instanceB.getQrToken(qrCodeId));
    }

    @Test
    @DisplayName("concurrent correct captcha verification consumes code once")
    void concurrentCorrectVerifyCaptcha_ConsumesCodeExactlyOnce() throws Exception {
        cache.put(AuthConsts.CAPTCHA_PREFIX + "captcha-race", new CaptchaServiceImpl.CaptchaEntry("AbCd"),
            Duration.ofMinutes(5));
        CaptchaServiceImpl instanceB = newService(cache);

        int threads = 8;
        java.util.concurrent.CountDownLatch ready = new java.util.concurrent.CountDownLatch(threads);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger successCount = new java.util.concurrent.atomic.AtomicInteger();
        List<Thread> workers = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                ready.countDown();
                try {
                    start.await();
                    if (instanceB.verifyCaptcha("captcha-race", "abcd")) {
                        successCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            t.start();
            workers.add(t);
        }

        assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
        start.countDown();
        for (Thread t : workers) {
            t.join(10000);
        }
        assertFalse(workers.stream().anyMatch(Thread::isAlive));
        assertEquals(1, successCount.get());
        assertFalse(instanceB.verifyCaptcha("captcha-race", "abcd"));
    }
}
