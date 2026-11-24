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
package top.ruilink.inkwash.base.consts;

/**
 * Authentication related constants.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface AuthConsts {
    // Image captcha prefix
    String CAPTCHA_PREFIX = "auth:captcha:";
    // SMS / email verification code prefix
    String VERIFY_CODE_PREFIX = "auth:code:";
    // Verification code failure counter prefix
    String VERIFY_CODE_ATTEMPTS_PREFIX = "auth:code:attempts:";
    // QR login state prefix; states append a ":scanned"/":confirmed"/":token" suffix
    String QR_CODE_PREFIX = "auth:qr:";
    String QR_SCANNED_SUFFIX = ":scanned";
    String QR_CONFIRMED_SUFFIX = ":confirmed";
    String QR_TOKEN_SUFFIX = ":token";
    // Login lock prefix
    String LOGIN_LOCK_PREFIX = "login:lock:";
    // Failed login counter prefix
    String LOGIN_ATTEMPT_PREFIX = "login:attempt:";
    // Login lock expiry prefix
    String LOGIN_LOCKTIME_PREFIX = "login:locktime:";

    // OAuth2 contract shared by SecurityConfig, OAuth2Controller and application-oauth.yaml.
    // The profile name must match spring.config.activate.on-profile in that YAML file;
    // the redirect URI must match the YAML registration.redirect-uri; the matcher is the
    // path Spring Security maps as the redirection endpoint.
    String OAUTH_PROFILE = "oauth";
    String OAUTH_REDIRECT_URI_TEMPLATE = "{baseUrl}/oauth2/callback/{registrationId}";
    String OAUTH_CALLBACK_PATH_PATTERN = "/oauth2/callback/*";
}
