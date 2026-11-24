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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.base.support.mail.MailSenderProvider;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.VerifyCodeStore;

/**
 * {@code EmailServiceImpl} no longer owns an SMTP path: it delegates delivery to
 * {@code base}'s {@link MailSenderProvider} and keeps only the verification-code
 * lifecycle. These tests lock the delegation contract; real SMTP delivery (UTF-8,
 * from-resolution, kill switch) is covered by {@code JavaMailSenderProviderTest}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class EmailServiceImplTest {

    private EmailServiceImpl buildEmailService(MailSenderProvider provider) {
        return new EmailServiceImpl(new VerifyCodeStore(new InMemoryCacheService()), new CredentialProperties(), provider);
    }

    @Test
    @DisplayName("sendMail - 直接委托 MailSenderProvider.send，并透传其 true 结果")
    void sendMail_delegatesToProvider_true() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send("li@example.com", "密码重置通知", "新密码为：Abcd1234!")).thenReturn(true);
        EmailServiceImpl emailService = buildEmailService(provider);

        boolean sent = emailService.sendMail("li@example.com", "密码重置通知", "新密码为：Abcd1234!");

        assertTrue(sent);
        verify(provider).send("li@example.com", "密码重置通知", "新密码为：Abcd1234!");
    }

    @Test
    @DisplayName("sendMail - provider 返回 false（mail.enabled=false 或无 sender）时透传 false")
    void sendMail_delegatesToProvider_false() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send("a@example.com", "subject", "body")).thenReturn(false);
        EmailServiceImpl emailService = buildEmailService(provider);

        assertFalse(emailService.sendMail("a@example.com", "subject", "body"));
        verify(provider).send("a@example.com", "subject", "body");
    }

    @Test
    @DisplayName("sendCode - 经 provider 发送验证码邮件，正文含验证码，且本地存储可校验")
    void sendCode_sendsViaProviderAndStoresCode() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("zhang@example.com"), eq("邮箱验证码"), argThat(text -> text != null))).thenReturn(true);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("zhang@example.com");

        assertNotNull(code);
        assertEquals(6, code.length());
        verify(provider).send(eq("zhang@example.com"), eq("邮箱验证码"), argThat(text -> text.contains(code)));
        assertTrue(emailService.verifyCode("zhang@example.com", code));
    }

    @Test
    @DisplayName("sendCode - provider 返回 false 时验证码仍存本地（开发回退），不抛异常")
    void sendCode_disabled_fallsBackToLocalStore() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(eq("dev@example.com"), eq("邮箱验证码"), argThat(text -> text != null))).thenReturn(false);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("dev@example.com");

        assertNotNull(code);
        assertEquals(6, code.length());
        assertTrue(emailService.verifyCode("dev@example.com", code), "未启用邮件时验证码仍应存在本地存储");
        verify(provider).send(eq("dev@example.com"), eq("邮箱验证码"), argThat(text -> text.contains(code)));
    }

    @Test
    @DisplayName("sendCode - 验证码为 6 位数字，多次生成互不相同（不可预测性回归锁）")
    void sendCode_codesAreSixDigitsAndDistinct() {
        MailSenderProvider provider = mock(MailSenderProvider.class);
        when(provider.send(anyString(), anyString(), anyString())).thenReturn(false);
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
        when(provider.send(eq("a@example.com"), eq("邮箱验证码"), argThat(text -> text != null))).thenReturn(false);
        EmailServiceImpl emailService = buildEmailService(provider);

        String code = emailService.sendCode("a@example.com");
        assertTrue(emailService.verifyCode("a@example.com", code));
        assertFalse(emailService.verifyCode("a@example.com", "000000"));

        emailService.clearCode("a@example.com");
        assertFalse(emailService.verifyCode("a@example.com", code));
    }
}