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
package top.ruilink.inkwash.base.support.mail;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * {@link MailSendPolicy} is the single delivery decision: only a real send
 * counts as delivered, every other outcome must stay distinguishable.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class MailSendPolicyTest {

    @Test
    @DisplayName("isDelivered - SENT 才视为已送达")
    void isDelivered_sent_returnsTrue() {
        assertTrue(MailSendPolicy.isDelivered(MailSendResult.SENT));
    }

    @ParameterizedTest
    @EnumSource(value = MailSendResult.class, names = { "DISABLED", "NO_SENDER", "FAILED" })
    @DisplayName("isDelivered - 非 SENT 一律视为未送达")
    void isDelivered_nonSent_returnsFalse(MailSendResult result) {
        assertFalse(MailSendPolicy.isDelivered(result));
    }
}
