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

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * JWT configuration properties bound to the jwt section of application.yml.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "auth.jwt")
public class JwtProperties {
    /**
     * The pinned signing algorithm. HS384 requires a key of at least 384 bits (48 bytes).
     */
    public static final String JWT_ALGORITHM = "HmacSHA384";
    /**
     * Minimum key length in bytes for {@link #JWT_ALGORITHM}.
     */
    public static final int MIN_SECRET_BYTES = 48;

    /**
     * JWT signing key. The length floor is enforced here as well as in
     * {@link #validate()} so an invalid key fails during property binding, before
     * any bean observes it.
     */
    @Size(min = MIN_SECRET_BYTES)
    private String secret;
    /**
     * Access token expiry in milliseconds.
     */
    private Long accessExpireTime = 86400000L;
    /**
     * Refresh token expiry in milliseconds.
     */
    private Long refreshExpireTime = 604800000L;
    /**
     * Token prefix, such as Bearer.
     */
    private String tokenPrefix;
    /**
     * Request header carrying the token.
     */
    private String header;
    /**
     * Token issuer.
     */
    private String issuer;

    /**
     * Validates the signing key at startup so a missing or weak secret fails
     * immediately with an actionable message instead of a placeholder-resolution
     * error or a silent algorithm downgrade on the first login.
     */
    @PostConstruct
    public void validate() {
        if (!StringUtils.hasText(secret) || isUnresolvedPlaceholder(secret)) {
            throw new IllegalStateException("[Inkwash] JWT signing key is missing (env AUTH_JWT_SECRET is not set). Refusing to start.");
        }
        int length = secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("[Inkwash] JWT signing key is too short: %d bytes, minimum is %d bytes.".formatted(length, MIN_SECRET_BYTES, JWT_ALGORITHM));
        }
    }

    /**
     * Detects a value that is still a literal <code>${...}</code> placeholder.
     */
    private boolean isUnresolvedPlaceholder(String value) {
        return value.startsWith("${") && value.endsWith("}");
    }
}
