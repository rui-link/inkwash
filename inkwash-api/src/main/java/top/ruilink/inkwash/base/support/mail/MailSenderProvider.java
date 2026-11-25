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

/**
 * SMTP provider declared by {@code base}: platform code sends a mail without
 * importing {@code security}'s {@code EmailService}. This is the single SMTP
 * exit; {@code mail.enabled} is the only kill switch.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface MailSenderProvider {

    /**
     * Sends a plain-text email over the configured SMTP channel.
     *
     * @return the concrete outcome: {@link MailSendResult#SENT} when handed to a
     *         real sender, {@link MailSendResult#DISABLED} when the
     *         {@code mail.enabled} kill switch is off,
     *         {@link MailSendResult#NO_SENDER} when {@code spring.mail.host} is
     *         not configured (no sender bean), or {@link MailSendResult#FAILED}
     *         when SMTP delivery failed. Never throws to the caller; callers can
     *         therefore report the real reason instead of guessing.
     */
    MailSendResult send(String to, String subject, String text);
}
