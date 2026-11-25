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
 * Outcome of one mail delivery attempt. Unlike a bare boolean, this keeps the
 * reason a mail was not sent so callers can report the real state instead of
 * collapsing everything into "mail disabled".
 *
 * @author Dyllon
 * @since 0.5.1
 */
public enum MailSendResult {

    /** Handed to a real SMTP sender successfully. */
    SENT,

    /** Suppressed by the {@code mail.enabled=false} kill switch. */
    DISABLED,

    /** No {@code JavaMailSender} bean is configured (no {@code spring.mail.host}). */
    NO_SENDER,

    /** A sender exists but the SMTP delivery failed. */
    FAILED
}
