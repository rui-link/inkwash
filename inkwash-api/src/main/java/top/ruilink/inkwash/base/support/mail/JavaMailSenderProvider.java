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

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;

/**
 * The single SMTP exit: adapts {@code base}'s {@link MailSenderProvider} onto
 * Spring Boot's auto-configured {@link JavaMailSender}, resolved lazily via
 * {@link ObjectProvider}. {@code mail.enabled} is checked first and is the only
 * kill switch — even when a sender bean exists, a disabled channel never
 * delivers. When nothing is configured (no {@code spring.mail.*}) the sender is
 * absent and {@link #send} reports {@link MailSendResult#NO_SENDER} instead of
 * throwing. Every non-success outcome keeps its reason so callers can report the
 * real delivery state.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class JavaMailSenderProvider implements MailSenderProvider {

    private final ObjectProvider<JavaMailSender> senderProvider;

    private final MailProperties mailProperties;

    public JavaMailSenderProvider(ObjectProvider<JavaMailSender> senderProvider, MailProperties mailProperties) {
        this.senderProvider = senderProvider;
        this.mailProperties = mailProperties;
    }

    @Override
    public MailSendResult send(String to, String subject, String text) {
        if (!mailProperties.isEnabled()) {
            log.warn("邮件未启用(mail.enabled=false)，无法投递: to={}, subject={}", to, subject);
            return MailSendResult.DISABLED;
        }
        JavaMailSender sender = senderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("邮件未配置(未装配 JavaMailSender)，无法投递: to={}, subject={}", to, subject);
            return MailSendResult.NO_SENDER;
        }
        try {
            MimeMessageHelper helper = new MimeMessageHelper(sender.createMimeMessage(), StandardCharsets.UTF_8.name());
            helper.setFrom(buildFrom(sender));
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            sender.send(helper.getMimeMessage());
            return MailSendResult.SENT;
        } catch (MessagingException | MailException e) {
            log.warn("邮件投递失败: to={}, subject={}, error={}", to, subject, e.getMessage());
            return MailSendResult.FAILED;
        }
    }

    /**
     * From resolution: configured {@code mail.from}, else the SMTP account, else
     * a safe fallback.
     */
    private String buildFrom(JavaMailSender sender) {
        if (StringUtils.hasText(mailProperties.getFrom())) {
            return mailProperties.getFrom();
        }
        if (sender instanceof JavaMailSenderImpl impl && StringUtils.hasText(impl.getUsername())) {
            return impl.getUsername();
        }
        return "no-reply@localhost";
    }
}
