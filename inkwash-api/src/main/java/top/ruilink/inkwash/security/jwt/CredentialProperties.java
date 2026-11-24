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
package top.ruilink.inkwash.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * Verification code and password attempt configuration.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "auth.credential")
public class CredentialProperties {
    @Min(1)
    private int smsExpireMinutes = 5;
    @Min(1)
    private int emailExpireMinutes = 10;
    @Min(1)
    private int qrExpireMinutes = 3;
    @Valid
    private PasswordConfig password = new PasswordConfig();

    @Data
    public static class PasswordConfig {
        @Min(1)
        private int maxErrorTimes = 5;
        @Min(1)
        private int lockMinutes = 15;
        @Min(1)
        private int captchaTriggerTimes = 3;
        @Min(1)
        private int captchaExpireMinutes = 15;
    }
}
