package top.ruilink.inkwash.base.advice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

/**
 * Global exception handler unit tests, including locale-dependent problem
 * details.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static final ResourceBundleMessageSource MESSAGES = new ResourceBundleMessageSource();

    static {
        MESSAGES.setBasename("i18n.messages");
        MESSAGES.setDefaultEncoding("UTF-8");
        // Without this, a zh_CN JVM falls back to the Chinese bundle for
        // Locale.ENGLISH.
        MESSAGES.setFallbackToSystemLocale(false);
    }

    @BeforeEach
    void setUpMessageSource() {
        new LocaleUtil(MESSAGES);
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void unknownStaticResourceReturns404InsteadOf500() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        ResponseEntity<ProblemDetail> response = handler
            .handleNoResourceFound(new NoResourceFoundException(HttpMethod.GET, "No static resource login", "/login"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("资源不存在: /login", response.getBody().getDetail());
        assertEquals("about:blank", response.getBody().getType().toString());
        assertEquals("Not Found", response.getBody().getTitle());
        assertNotNull(response.getBody().getProperties().get("timestamp"));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("localizedDetails")
    void localizedDetailsFollowRequestLocale(Locale locale, String expectedDetail,
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> call) {
        LocaleContextHolder.setLocale(locale);

        ResponseEntity<ProblemDetail> response = call.apply(handler);

        assertEquals(expectedDetail, response.getBody().getDetail());
        assertEquals("about:blank", response.getBody().getType().toString());
        assertNotNull(response.getBody().getProperties().get("timestamp"));
    }

    private static Stream<Arguments> localizedDetails() {
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> missingParam = h -> h
            .handleMissingParam(new MissingServletRequestParameterException("id", "Long"));
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> methodNotAllowed = h -> h
            .handleMethodNotSupported(new HttpRequestMethodNotSupportedException("PATCH"));
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> mediaType = h -> h
            .handleMediaTypeNotSupported(new HttpMediaTypeNotSupportedException("application/json"));
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> notFound = h -> h
            .handleNoResourceFound(new NoResourceFoundException(HttpMethod.GET, "No static resource login", "/login"));
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> busy = h -> h
            .handleRuntimeException(new IllegalStateException("boom"));
        Function<GlobalExceptionHandler, ResponseEntity<ProblemDetail>> internal = h -> h
            .handleException(new Exception("boom"));

        return Stream.of(Arguments.of(Locale.ENGLISH, "Missing required parameter: id", missingParam),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "缺少必要参数: id", missingParam),
            Arguments.of(Locale.ENGLISH, "Unsupported request method: PATCH", methodNotAllowed),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "不支持的请求方法: PATCH", methodNotAllowed),
            Arguments.of(Locale.ENGLISH, "Unsupported Content-Type", mediaType),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "不支持的Content-Type", mediaType),
            Arguments.of(Locale.ENGLISH, "Resource not found: /login", notFound),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "资源不存在: /login", notFound),
            Arguments.of(Locale.ENGLISH, "System busy, please try again later", busy),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "系统繁忙，请稍后再试", busy),
            Arguments.of(Locale.ENGLISH, "Internal server error", internal),
            Arguments.of(Locale.SIMPLIFIED_CHINESE, "系统内部错误", internal));
    }
}
