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
package top.ruilink.inkwash.security.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Rate limiting quotas for authentication endpoints.
 *
 * <p>Buckets are in-process (single-instance deployment, see system-design);
 * dimensions: client IP for HTTP endpoints, phone number for SMS codes.</p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "auth.rate-limit")
public class RateLimitProperties {

    /** Master switch so operators can disable limiting in emergencies. */
    private boolean enabled = true;

    /** POST /api/auth/login per client IP. */
    private Limit loginIp = new Limit(10, 60);

    /** Code-sending and registration endpoints per client IP. */
    private Limit codeIp = new Limit(20, 3600);

    /** SMS codes per phone number, per minute. */
    private Limit codePhone = new Limit(1, 60);

    /** SMS codes per phone number, per day. */
    private Limit codePhoneDaily = new Limit(10, 86400);

    /** QR login endpoints per client IP. */
    private Limit qrIp = new Limit(60, 60);

    @Data
    public static class Limit {
        @Min(1)
        private int count;
        /** Window in seconds. */
        @Min(1)
        private int durationSeconds;

        public Limit() {
        }

        public Limit(int count, int durationSeconds) {
            this.count = count;
            this.durationSeconds = durationSeconds;
        }
    }
}
