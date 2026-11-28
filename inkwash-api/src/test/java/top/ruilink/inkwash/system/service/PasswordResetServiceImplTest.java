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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.enums.IdentityType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.provider.TokenRevocationProvider;
import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.base.support.mail.JavaMailSenderProvider;
import top.ruilink.inkwash.base.support.mail.MailProperties;
import top.ruilink.inkwash.base.support.mail.MailSendResult;
import top.ruilink.inkwash.base.support.mail.MailSenderProvider;
import top.ruilink.inkwash.system.api.view.ResetPasswordView;
import top.ruilink.inkwash.system.domain.SysAccount;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.enums.UserStatus;
import top.ruilink.inkwash.system.mapper.AccountMapper;
import top.ruilink.inkwash.system.mapper.UserMapper;
import top.ruilink.inkwash.system.service.impl.PasswordResetServiceImpl;

/**
 * Password reset behaviour: mail before write, revoke after commit.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetServiceImplTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private AccountMapper accountMapper;

    @Mock
    private IdentityService identityService;

    @Mock
    private MailSenderProvider mailSenderProvider;

    @Mock
    private TokenRevocationProvider tokenRevocationProvider;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private PasswordResetServiceImpl passwordResetService;

    private SysUser withEmail;
    private SysUser withoutEmail;

    @BeforeEach
    void setUp() {
        try {
            var field = CryptoUtil.class.getDeclaredField("passwordEncoder");
            field.setAccessible(true);
            field.set(null, new BCryptPasswordEncoder(12));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<org.springframework.transaction.TransactionStatus> callback = invocation
                .getArgument(0, Consumer.class);
            callback.accept(new SimpleTransactionStatus());
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        withEmail = new SysUser();
        withEmail.setId(1L);
        withEmail.setNickname("alice");
        withEmail.setPhone("13800138001");
        withEmail.setEmail("alice@example.com");
        withEmail.setStatus(UserStatus.ENABLE);

        withoutEmail = new SysUser();
        withoutEmail.setId(3L);
        withoutEmail.setNickname("charlie");
        withoutEmail.setStatus(UserStatus.ENABLE);
    }

    @Test
    @DisplayName("重置密码成功：不回传明文，邮件发出后写库并全量吊销旧令牌")
    void resetPassword_Success() {
        when(userMapper.selectById(1L)).thenReturn(withEmail);
        when(accountMapper.selectByUserId(1L)).thenReturn(List.of());
        when(mailSenderProvider.send(eq("alice@example.com"), anyString(), anyString())).thenReturn(MailSendResult.SENT);

        ResetPasswordView view = passwordResetService.resetPassword(1L);

        verify(accountMapper).create(any(SysAccount.class));
        assertNotNull(view);
        assertEquals(1L, view.getUserId());
        assertTrue(view.isEmailSent(), "发送成功时 emailSent 应为 true");
        assertEquals("alice@example.com", view.getEmail(), "视图应告知发送目标邮箱");
        verify(mailSenderProvider).send(eq("alice@example.com"), anyString(), anyString());
        verify(tokenRevocationProvider).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("重置密码响应体不再包含 password 字段（明文不出网）")
    void resetPasswordView_HasNoPasswordField() {
        Field password = null;
        try {
            password = ResetPasswordView.class.getDeclaredField("password");
        } catch (NoSuchFieldException expected) {
            // 目的即如此
        }
        assertNull(password, "ResetPasswordView.password 必须移除：明文一次性密码不应随响应下发");
    }

    @Test
    @DisplayName("存在密码账号时更新而非创建，并吊销旧令牌")
    void resetPassword_UpdatesExistingPasswordAccount() {
        when(userMapper.selectById(1L)).thenReturn(withEmail);
        SysAccount passwordAccount = new SysAccount();
        passwordAccount.setId(10L);
        passwordAccount.setUserId(1L);
        passwordAccount.setAuthType(AuthType.PASSWORD);
        when(accountMapper.selectByUserId(1L)).thenReturn(List.of(passwordAccount));
        when(mailSenderProvider.send(eq("alice@example.com"), anyString(), anyString())).thenReturn(MailSendResult.SENT);

        ResetPasswordView view = passwordResetService.resetPassword(1L);

        verify(accountMapper).update(passwordAccount);
        verify(accountMapper, never()).create(any(SysAccount.class));
        assertTrue(view.isEmailSent());
        verify(tokenRevocationProvider).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("新账号缺少手机声明时回退到 user_{id} 身份")
    void resetPassword_CreatesAccountWithFallbackIdentity() {
        when(userMapper.selectById(1L)).thenReturn(withEmail);
        when(accountMapper.selectByUserId(1L)).thenReturn(List.of());
        when(identityService.findByTypeValue(IdentityType.PHONE, "13800138001")).thenReturn(null);
        when(mailSenderProvider.send(eq("alice@example.com"), anyString(), anyString())).thenReturn(MailSendResult.SENT);

        passwordResetService.resetPassword(1L);

        verify(accountMapper).create(any(SysAccount.class));
        verify(identityService).findByTypeValue(IdentityType.PHONE, "13800138001");
    }

    @ParameterizedTest
    @EnumSource(value = MailSendResult.class, names = {"DISABLED", "NO_SENDER", "FAILED"})
    @DisplayName("非 SENT 投递结果：抛 error.mail.send_failed，不写库、不吊销")
    void resetPassword_EmailNotSent_FailsWithoutWrite(MailSendResult result) {
        when(userMapper.selectById(1L)).thenReturn(withEmail);
        when(accountMapper.selectByUserId(1L)).thenReturn(List.of());
        when(mailSenderProvider.send(eq("alice@example.com"), anyString(), anyString()))
            .thenReturn(result);

        BusinessException ex = assertThrows(BusinessException.class, () -> passwordResetService.resetPassword(1L));

        assertEquals("error.mail.send_failed", ex.getMessageKey());
        verify(accountMapper, never()).create(any(SysAccount.class));
        verify(accountMapper, never()).update(any(SysAccount.class));
        verify(tokenRevocationProvider, never()).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("mail.enabled=false：真实 provider 返回 DISABLED，重置不发信、不落库、不吊销（kill switch 回归）")
    void resetPassword_MailDisabled_DoesNotSendOrWrite() {
        JavaMailSender smtpSender = mock(JavaMailSender.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> senderProvider = mock(ObjectProvider.class);
        when(senderProvider.getIfAvailable()).thenReturn(smtpSender);
        MailProperties mailProperties = new MailProperties();
        mailProperties.setEnabled(false);
        MailSenderProvider disabledProvider = new JavaMailSenderProvider(senderProvider, mailProperties);

        PasswordResetServiceImpl service = new PasswordResetServiceImpl(userMapper, accountMapper, identityService,
            disabledProvider, tokenRevocationProvider, transactionTemplate);
        when(userMapper.selectById(1L)).thenReturn(withEmail);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.resetPassword(1L));

        assertEquals("error.mail.send_failed", ex.getMessageKey());
        // enabled=false 必须在解析 sender 之前短路：底层 SMTP 完全不被触碰
        verifyNoInteractions(smtpSender);
        verify(accountMapper, never()).create(any(SysAccount.class));
        verify(accountMapper, never()).update(any(SysAccount.class));
        verify(tokenRevocationProvider, never()).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("SMTP 投递失败：报告真实邮件失败原因，不误报为用户未绑定邮箱")
    void resetPassword_SmtpFailure_ReportsMailErrorNotNoEmail() {
        JavaMailSenderImpl deadSender = new JavaMailSenderImpl();
        deadSender.setHost("127.0.0.1");
        deadSender.setPort(1); // 无监听端口，连接将被拒绝
        deadSender.setDefaultEncoding("UTF-8");
        Properties props = new Properties();
        props.setProperty("mail.smtp.connectiontimeout", "1000");
        props.setProperty("mail.smtp.timeout", "1000");
        deadSender.setJavaMailProperties(props);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> senderProvider = mock(ObjectProvider.class);
        when(senderProvider.getIfAvailable()).thenReturn(deadSender);
        MailProperties mailProperties = new MailProperties();
        mailProperties.setEnabled(true);
        MailSenderProvider failingProvider = new JavaMailSenderProvider(senderProvider, mailProperties);
        PasswordResetServiceImpl service = new PasswordResetServiceImpl(userMapper, accountMapper, identityService,
            failingProvider, tokenRevocationProvider, transactionTemplate);
        when(userMapper.selectById(1L)).thenReturn(withEmail);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.resetPassword(1L));

        assertEquals("error.mail.send_failed", ex.getMessageKey(),
            "SMTP 失败必须报告真实原因，不能误报为 error.user.no_email");
        verify(accountMapper, never()).create(any(SysAccount.class));
        verify(tokenRevocationProvider, never()).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("用户没有邮箱：抛 error.user.no_email，不发邮件不写库")
    void resetPassword_NoEmail_FailsWithoutWrite() {
        when(userMapper.selectById(3L)).thenReturn(withoutEmail);

        BusinessException ex = assertThrows(BusinessException.class, () -> passwordResetService.resetPassword(3L));

        assertEquals("error.user.no_email", ex.getMessageKey());
        verify(mailSenderProvider, never()).send(anyString(), anyString(), anyString());
        verify(accountMapper, never()).create(any(SysAccount.class));
        verify(accountMapper, never()).update(any(SysAccount.class));
        verify(tokenRevocationProvider, never()).revokeAllForUser(3L);
    }

    @Test
    @DisplayName("写库事务失败：旧令牌不吊销，旧密码继续可用")
    void resetPassword_TransactionFails_DoesNotRevokeTokens() {
        when(userMapper.selectById(1L)).thenReturn(withEmail);
        when(mailSenderProvider.send(eq("alice@example.com"), anyString(), anyString())).thenReturn(MailSendResult.SENT);
        doThrow(new IllegalStateException("db down")).when(transactionTemplate).executeWithoutResult(any());

        assertThrows(IllegalStateException.class, () -> passwordResetService.resetPassword(1L));

        verify(tokenRevocationProvider, never()).revokeAllForUser(1L);
    }

    @Test
    @DisplayName("重置不存在用户的密码抛出异常")
    void resetPassword_UserNotFound() {
        when(userMapper.selectById(999L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> passwordResetService.resetPassword(999L));
    }

    @Test
    @DisplayName("已删除用户拒绝重置")
    void resetPassword_DeletedUser() {
        SysUser deleted = new SysUser();
        deleted.setId(4L);
        deleted.setStatus(UserStatus.DELETED);
        when(userMapper.selectById(4L)).thenReturn(deleted);

        BusinessException ex = assertThrows(BusinessException.class, () -> passwordResetService.resetPassword(4L));

        assertEquals("error.user.deleted", ex.getMessageKey());
    }

    @Test
    @DisplayName("PasswordResetServiceImpl 源码不得引用任何 security 类型（含 FQN 绕过）")
    void passwordResetSource_hasNoSecurityReference() throws IOException {
        Path source = Path.of("src/main/java/top/ruilink/inkwash/system/service/impl/PasswordResetServiceImpl.java");
        String src = Files.readString(source, StandardCharsets.UTF_8);

        assertFalse(src.contains("top.ruilink.inkwash.security"),
            "system 不得引用 security 类型；令牌吊销必须经 base.provider.TokenRevocationProvider 开口");
    }
}
