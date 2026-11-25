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
package top.ruilink.inkwash.base.support.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;

import jakarta.mail.Message;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeUtility;

/**
 * The single SMTP exit. {@code mail.enabled} is the only kill switch: even when
 * a {@link JavaMailSender} bean exists, a disabled channel must never deliver.
 * Real delivery is exercised against an embedded GreenMail server so the UTF-8
 * {@code MimeMessageHelper} path and the from-resolution chain stay covered.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class JavaMailSenderProviderTest {

    private GreenMail greenMail;

    @AfterEach
    void tearDown() {
        if (greenMail != null) {
            greenMail.stop();
            greenMail = null;
        }
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return provider;
    }

    private MailProperties props(boolean enabled, String from) {
        MailProperties properties = new MailProperties();
        properties.setEnabled(enabled);
        properties.setFrom(from);
        return properties;
    }

    private JavaMailSenderImpl greenMailSender() {
        ServerSetup setup = new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP);
        greenMail = new GreenMail(setup);
        greenMail.start();

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(greenMail.getSmtp().getPort());
        sender.setDefaultEncoding("UTF-8");
        Properties props = new Properties();
        props.setProperty("mail.smtp.connectiontimeout", "2000");
        props.setProperty("mail.smtp.timeout", "2000");
        sender.setJavaMailProperties(props);
        return sender;
    }

    private String decodeSubject(MimeMessage message) throws Exception {
        return MimeUtility.decodeText(message.getSubject());
    }

    @Test
    @DisplayName("kill switch：mail.enabled=false 但 JavaMailSender 存在时不发送，返回 false")
    void send_disabled_neverSends() {
        JavaMailSender sender = mock(JavaMailSender.class);
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(sender),
            props(false, "no-reply@example.com"));

        MailSendResult sent = provider.send("a@example.com", "subject", "body");

        assertEquals(MailSendResult.DISABLED, sent, "mail.enabled=false 时必须返回 DISABLED");
        verify(sender, never()).send(any(MimeMessage.class));
        verify(sender, never()).send(any(SimpleMailMessage.class));
        verifyNoInteractions(sender);
    }

    @Test
    @DisplayName("mail.enabled=true 但无 JavaMailSender（spring.mail.host 未配置）返回 false")
    void send_enabledButNoSender_returnsFalse() {
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(null), props(true, ""));

        assertEquals(MailSendResult.NO_SENDER, provider.send("a@example.com", "subject", "body"));
    }

    @Test
    @DisplayName("启用时经 MimeMessageHelper + UTF-8 真实发送，收件人/主题/正文/from 正确")
    void send_enabled_sendsRealMail() throws Exception {
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(greenMailSender()),
            props(true, "no-reply@example.com"));

        MailSendResult sent = provider.send("li@example.com", "密码重置通知", "新密码为：Abcd1234!");

        assertEquals(MailSendResult.SENT, sent);
        assertTrue(greenMail.waitForIncomingEmail(5000, 1), "SMTP 应收到一封邮件");

        MimeMessage received = greenMail.getReceivedMessages()[0];
        assertEquals("li@example.com",
            ((InternetAddress) received.getRecipients(Message.RecipientType.TO)[0]).getAddress());
        assertEquals("no-reply@example.com", ((InternetAddress) received.getFrom()[0]).getAddress());
        assertEquals("密码重置通知", decodeSubject(received));
        assertEquals("新密码为：Abcd1234!", received.getContent().toString());
    }

    @Test
    @DisplayName("from 回退：mail.from 为空时用 SMTP username")
    void send_fromFallsBackToSmtpUsername() throws Exception {
        JavaMailSenderImpl sender = greenMailSender();
        sender.setUsername("smtp-account@example.com");
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(sender), props(true, ""));

        assertEquals(MailSendResult.SENT, provider.send("li@example.com", "subject", "body"));
        assertTrue(greenMail.waitForIncomingEmail(5000, 1));

        MimeMessage received = greenMail.getReceivedMessages()[0];
        assertEquals("smtp-account@example.com", ((InternetAddress) received.getFrom()[0]).getAddress());
    }

    @Test
    @DisplayName("from 回退：mail.from 与 SMTP username 均为空时用 no-reply@localhost")
    void send_fromFallsBackToNoReplyLocalhost() throws Exception {
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(greenMailSender()), props(true, ""));

        assertEquals(MailSendResult.SENT, provider.send("li@example.com", "subject", "body"));
        assertTrue(greenMail.waitForIncomingEmail(5000, 1));

        MimeMessage received = greenMail.getReceivedMessages()[0];
        assertEquals("no-reply@localhost", ((InternetAddress) received.getFrom()[0]).getAddress());
    }

    @Test
    @DisplayName("SMTP 发送失败时记录告警并返回 false，不向调用方抛异常")
    void send_smtpFailure_returnsFalse() {
        JavaMailSenderImpl deadSender = new JavaMailSenderImpl();
        deadSender.setHost("127.0.0.1");
        deadSender.setPort(1); // 无监听端口，连接将被拒绝
        deadSender.setDefaultEncoding("UTF-8");
        Properties props = new Properties();
        props.setProperty("mail.smtp.connectiontimeout", "2000");
        props.setProperty("mail.smtp.timeout", "2000");
        deadSender.setJavaMailProperties(props);
        JavaMailSenderProvider provider = new JavaMailSenderProvider(providerOf(deadSender),
            props(true, "no-reply@example.com"));

        assertEquals(MailSendResult.FAILED, provider.send("a@example.com", "subject", "body"),
            "SMTP 连接失败应返回 FAILED，不能与 mail.enabled=false 混为一谈");
    }
}