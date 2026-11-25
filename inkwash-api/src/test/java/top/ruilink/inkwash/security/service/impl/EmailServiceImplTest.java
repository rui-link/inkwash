/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.base.support.mail.MailSendResult;
import top.ruilink.inkwash.base.support.mail.MailSenderProvider;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.VerifyCodeStore;

/**
 * {@code EmailServiceImpl} no longer owns an SMTP path: it delegates delivery to
 * {@code base}'s {@link MailSenderProvider} and keeps only the verification-code
 * lifecycle. These tests lock the delegation contract and, crucially, that the
 * concrete {@link MailSendResult} is never collapsed into a misleading "mail
 * disabled" claim. Real SMTP delivery is covered by {@code JavaMailSenderProviderTest}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class EmailServiceImplTest {

    private ListAppender<ILoggingEvent> logAppender;
    private Logger emailServiceLogger;

    @BeforeEach
    void setUp() {
        emailServiceLogger = (Logger) LoggerFactory.getLogger(EmailServiceImpl.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        emailServiceLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        emailServiceLogger.detachAppender(logAppender);
    }

    private EmailServiceImpl buildEmailService(MailSenderProvider provider) {
        return new EmailServiceImpl(new VerifyCodeStore(new InMemoryCacheService()), new CredentialProperties(), provider);
    }

    private String loggedMessages() {
        return String.join(" | ", logAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
    }

    @Test
    @DisplayName("sendMail - 直接委托 MailSenderProvider.send，并原样透传结果")
    void sendMail_delegatesToProvider_preservesResult() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send("li@example.com", "密码重置通知", "新密码为：Abcd1234!"))
            .thenReturn(MailSendResult.SENT);
        EmailServiceImpl emailService = buildEmailService(provider);

        MailSendResult result = emailService.sendMail("li@example.com", "密码重置通知", "新密码为：Abcd1234!");

        assertEquals(MailSendResult.SENT, result);
        verify(provider).send("li@example.com", "密码重置通知", "新密码为：Abcd1234!");
    }

    @Test
    @DisplayName("sendMail - SMTP 失败原因不得被折叠成 DISABLED 或未启用")
    void sendMail_delegatesToProvider_doesNotMaskFailure() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send("a@example.com", "subject", "body")).thenReturn(MailSendResult.FAILED);
        EmailServiceImpl emailService = buildEmailService(provider);

        assertEquals(MailSendResult.FAILED, emailService.sendMail("a@example.com", "subject", "body"));
        verify(provider).send("a@example.com", "subject", "body");
    }

    @Test
    @DisplayName("sendCode - 经 provider 发送验证码邮件，正文含验证码，且本地存储可校验")
    void sendCode_sendsViaProviderAndStoresCode() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("zhang@example.com"), eq("邮箱验证码"), argThat(text -> text != null)))
            .thenReturn(MailSendResult.SENT);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("zhang@example.com");

        assertNotNull(code);
        assertEquals(6, code.length());
        verify(provider).send(eq("zhang@example.com"), eq("邮箱验证码"), argThat(text -> text.contains(code)));
        assertTrue(emailService.verifyCode("zhang@example.com", code));
        assertTrue(loggedMessages().contains("邮箱验证码已发送"), "应如实记录发送成功: " + loggedMessages());
    }

    @Test
    @DisplayName("sendCode - mail.enabled=false 时验证码仍存本地，日志如实标注未启用")
    void sendCode_disabled_fallsBackToLocalStore() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("dev@example.com"), eq("邮箱验证码"), argThat(text -> text != null)))
            .thenReturn(MailSendResult.DISABLED);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("dev@example.com");

        assertNotNull(code);
        assertEquals(6, code.length());
        assertTrue(emailService.verifyCode("dev@example.com", code), "未启用邮件时验证码仍应存在本地存储");
        verify(provider).send(eq("dev@example.com"), eq("邮箱验证码"), argThat(text -> text.contains(code)));
        assertTrue(loggedMessages().contains("邮件未启用"), "应如实记录 kill switch: " + loggedMessages());
    }

    @Test
    @DisplayName("sendCode - 未配置 SMTP 发送器时日志不得误报为邮件未启用")
    void sendCode_noSender_logsRealReason() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("dev@example.com"), eq("邮箱验证码"), anyString()))
            .thenReturn(MailSendResult.NO_SENDER);
        EmailServiceImpl emailService = buildEmailService(provider);

        emailService.sendCode("dev@example.com");

        assertTrue(loggedMessages().contains("未配置 SMTP 发送器"), "应如实记录无 sender: " + loggedMessages());
        assertFalse(loggedMessages().contains("邮件未启用"), "无 sender 不等于 mail.enabled=false: " + loggedMessages());
    }

    @Test
    @DisplayName("sendCode - SMTP 投递失败时以 WARN 如实记录，不得声称邮件未启用")
    void sendCode_smtpFailure_logsRealReason() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("dev@example.com"), eq("邮箱验证码"), anyString()))
            .thenReturn(MailSendResult.FAILED);
        EmailServiceImpl emailService = buildEmailService(provider);

        emailService.sendCode("dev@example.com");

        boolean warned = logAppender.list.stream()
            .anyMatch(e -> e.getLevel() == Level.WARN && e.getFormattedMessage().contains("投递失败"));
        assertTrue(warned, "投递失败必须 WARN 记录: " + loggedMessages());
        assertFalse(loggedMessages().contains("邮件未启用"), "SMTP 失败不能归因为未启用: " + loggedMessages());
    }

    @Test
    @DisplayName("sendCode - 验证码为 6 位数字，多次生成互不相同（不可预测性回归锁）")
    void sendCode_codesAreSixDigitsAndDistinct() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(anyString(), anyString(), anyString())).thenReturn(MailSendResult.DISABLED);
        EmailServiceImpl emailService = buildEmailService(provider);
        Set<String> codes = new HashSet<>();

        for (int i = 0; i < 100; i++) {
            String code = emailService.sendCode("user" + i + "@example.com");
            assertEquals(6, code.length());
            assertTrue(code.matches("\\d{6}"));
            assertTrue(codes.add(code));
        }
        assertEquals(100, codes.size());
    }

    @Test
    @DisplayName("verifyCode/clearCode - 仍由本地存储承载，清除后不可再校验")
    void verifyAndClearCode_useLocalStore() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("a@example.com"), eq("邮箱验证码"), anyString()))
            .thenReturn(MailSendResult.DISABLED);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("a@example.com");
        assertTrue(emailService.verifyCode("a@example.com", code));
        assertFalse(emailService.verifyCode("a@example.com", "000000"));

        emailService.clearCode("a@example.com");
        assertFalse(emailService.verifyCode("a@example.com", code));
    }
}
