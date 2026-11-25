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
package top.ruilink.inkwash.security.service;

import top.ruilink.inkwash.base.support.mail.MailSendResult;

/**
 * Email verification code service.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface EmailService {

    /**
     * Sends a verification code to the given address and returns it, returned
     * directly during development to ease integration testing.
     */
    String sendCode(String email);

    /**
     * Sends a general purpose email over the real SMTP channel and passes the
     * {@link MailSendResult} through unchanged, so callers never have to guess
     * whether a failed send means "disabled" or "delivery failed".
     */
    MailSendResult sendMail(String to, String subject, String text);

    boolean verifyCode(String email, String code);

    void clearCode(String email);
}
