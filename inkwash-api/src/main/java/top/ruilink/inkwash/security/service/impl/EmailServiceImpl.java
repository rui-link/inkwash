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

import java.security.SecureRandom;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.support.mail.MailSendResult;
import top.ruilink.inkwash.base.support.mail.MailSenderProvider;
import top.ruilink.inkwash.base.support.mask.MaskUtil;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.EmailService;
import top.ruilink.inkwash.security.service.VerifyCodeStore;

/**
 * Email verification code and general purpose mail service implementation.
 *
 * <p>
 * Delivery is delegated to {@code base}'s {@link MailSenderProvider}, the single
 * SMTP exit governed by {@code mail.enabled} (false by default). This class keeps
 * only the verification-code lifecycle (generation, storage, validation); it no
 * longer talks to {@code JavaMailSender} directly, so the kill switch cannot be
 * bypassed.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class EmailServiceImpl implements EmailService {

    // Verification codes are security tokens: use a CSPRNG instead of the
    // predictable ThreadLocalRandom so they cannot be recovered from a few
    // observed codes.
    private static final SecureRandom CODE_RANDOM = new SecureRandom();

    private final VerifyCodeStore store;
    private final CredentialProperties credentialConfig;
    private final MailSenderProvider mailSenderProvider;

    public EmailServiceImpl(VerifyCodeStore store, CredentialProperties credentialConfig,
        MailSenderProvider mailSenderProvider) {
        this.store = store;
        this.credentialConfig = credentialConfig;
        this.mailSenderProvider = mailSenderProvider;
    }

    @Override
    public String sendCode(String email) {
        String code = String.valueOf(CODE_RANDOM.nextInt(900000) + 100000);
        store.save(email, code, credentialConfig.getEmailExpireMinutes());
        String text = "您的验证码为：" + code + "，有效期" + credentialConfig.getEmailExpireMinutes() + "分钟，请勿向他人泄露。";
        // Keep the real outcome visible: the single SMTP exit already distinguishes
        // a disabled channel from a missing sender and from a delivery failure.
        // Collapsing them here would misreport a broken SMTP as "mail disabled".
        MailSendResult result = mailSenderProvider.send(email, "邮箱验证码", text);
        String maskedEmail = MaskUtil.maskEmail(email);
        switch (result) {
            case SENT -> log.info("邮箱验证码已发送, email={}", maskedEmail);
            case DISABLED -> log.info("邮箱验证码已生成但邮件未启用, email={}", maskedEmail);
            case NO_SENDER -> log.info("邮箱验证码已生成但未配置 SMTP 发送器, email={}", maskedEmail);
            case FAILED -> log.warn("邮箱验证码已生成但投递失败, email={}", maskedEmail);
        }
        // The code stays in local storage for development regardless of delivery.
        return code;
    }

    @Override
    public MailSendResult sendMail(String to, String subject, String text) {
        return mailSenderProvider.send(to, subject, text);
    }

    @Override
    public boolean verifyCode(String email, String code) {
        return store.verify(email, code);
    }

    @Override
    public void clearCode(String email) {
        store.clear(email);
    }
}