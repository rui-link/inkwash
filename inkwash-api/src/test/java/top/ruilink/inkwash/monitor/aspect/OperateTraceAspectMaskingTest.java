package top.ruilink.inkwash.monitor.aspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.json.JsonMapper;
import top.ruilink.inkwash.monitor.domain.Journal;
import top.ruilink.inkwash.monitor.service.JournalService;
import top.ruilink.inkwash.monitor.support.AuditLossMetrics;

/**
 * Verifies that operation trace masking is structural and never leaks secrets
 * hidden behind escaped quotes, nested objects, or arrays.
 */
class OperateTraceAspectMaskingTest {

    private final JournalService journalService = mock(JournalService.class);
    private final OperateTraceAspect aspect = new OperateTraceAspect(JsonMapper.builder().build(), journalService,
        mock(AuditLossMetrics.class));

    @Test
    void masksEscapedQuotesAndLeavesValidJson() throws Throwable {
        String secret = "a\"secretTail999";
        String param = trace(Map.of("nickname", "bob", "password", secret));

        assertFalse(param.contains("secretTail999"), "password tail after escaped quote must never be logged");
        assertEquals("bob", JsonMapper.builder().build().readTree(param).get("nickname").asString());
        assertEquals("***", JsonMapper.builder().build().readTree(param).get("password").asString());
    }

    @Test
    void masksNestedObjectsArraysAndNonStringValues() throws Throwable {
        String param = trace(Map.of("outer", Map.of("items", List.of(
            Map.of("newPassword", 123456, "smsCode", "9\"876"),
            Map.of("nested", Map.of("confirmPassword", List.of("a", "b")))))));

        var tree = JsonMapper.builder().build().readTree(param);
        assertEquals("***", tree.at("/outer/items/0/newPassword").asString());
        assertEquals("***", tree.at("/outer/items/0/smsCode").asString());
        assertEquals("***", tree.at("/outer/items/1/nested/confirmPassword").asString());
        assertFalse(param.contains("123456"));
        assertFalse(param.contains("876"));
    }

    private String trace(Object arg) throws Throwable {
        ProceedingJoinPoint point = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(point.getSignature()).thenReturn(signature);
        when(signature.getDeclaringType()).thenReturn(OperateTraceAspectMaskingTest.class);
        when(signature.getName()).thenReturn("sample");
        when(signature.getMethod()).thenReturn(OperateTraceAspectMaskingTest.class.getMethod("sample"));
        when(point.getArgs()).thenReturn(new Object[] { arg });
        when(point.proceed()).thenReturn("ok");

        aspect.around(point);

        ArgumentCaptor<Journal> captor = ArgumentCaptor.forClass(Journal.class);
        verify(journalService).save(captor.capture());
        return captor.getValue().getParam();
    }

    public void sample() {
    }
}
