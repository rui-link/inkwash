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

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Ports {@code base}'s {@link MailSenderPort} onto Spring Boot's
 * auto-configured {@link JavaMailSender}, resolved lazily via
 * {@link ObjectProvider}: when nothing is configured (no {@code spring.mail.*})
 * the sender is absent and {@link #send} reports {@code false} instead of
 * throwing, mirroring {@code security}'s {@code EmailService} semantics (review
 * api D9).
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class JavaMailSenderPort implements MailSenderPort {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    private final String configuredFrom;

    public JavaMailSenderPort(ObjectProvider<JavaMailSender> mailSenderProvider,
        @org.springframework.beans.factory.annotation.Value("${mail.from:}") String configuredFrom) {
        this.mailSenderProvider = mailSenderProvider;
        this.configuredFrom = configuredFrom;
    }

    @Override
    public boolean send(String to, String subject, String text) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("邮件未配置(未装配 JavaMailSender)，无法投递: to={}, subject={}", to, subject);
            return false;
        }
        try {
            // Same from-resolution guards as EmailServiceImpl: configured
            // mail.from, else the SMTP account, else a safe fallback.
            String from = "no-reply@localhost";
            if (configuredFrom != null && !configuredFrom.isBlank()) {
                from = configuredFrom;
            } else if (sender instanceof org.springframework.mail.javamail.JavaMailSenderImpl impl
                && impl.getUsername() != null && !impl.getUsername().isBlank()) {
                from = impl.getUsername();
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(text);
            sender.send(message);
            return true;
        } catch (Exception e) {
            log.warn("邮件投递失败: to={}, subject={}, error={}", to, subject, e.getMessage());
            return false;
        }
    }
}
