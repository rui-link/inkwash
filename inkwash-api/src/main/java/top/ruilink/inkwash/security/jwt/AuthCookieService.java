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

import java.util.concurrent.TimeUnit;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import top.ruilink.inkwash.security.guard.AuthCookieProperties;

/**
 * HttpOnly cookie token read and write (H-FS-3). Browser clients, detected by
 * X-Requested-With or a secure_* cookie, receive tokens through Set-Cookie on
 * the response.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Service
public class AuthCookieService {
    /**
     * QR SSE subscription tokens are delivered through an HttpOnly cookie instead
     * of the query string so the gateway access log can never record the secret.
     * The cookie is named per QR id so two login tabs stay independent.
     */
    private static final String QR_SSE_COOKIE_PREFIX = "qr_sse_";
    private static final String QR_SSE_COOKIE_PATH = "/api/auth/qr";

    private final AuthCookieProperties properties;
    private final JwtProperties jwtConfig;

    public AuthCookieService(AuthCookieProperties properties, JwtProperties jwtConfig) {
        this.properties = properties;
        this.jwtConfig = jwtConfig;
    }

    /**
     * Whether the current request is a browser request, carrying X-Requested-With:
     * XMLHttpRequest or any secure_* cookie.
     */
    public boolean isBrowserRequest(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        if ("XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
            return true;
        }
        return hasCookie(request, properties.getAccessCookie()) || hasCookie(request, properties.getRefreshCookie());
    }

    public void writeTokens(HttpServletResponse response, String accessToken, String refreshToken) {
        if (!properties.isEnabled()) {
            return;
        }
        response.addHeader("Set-Cookie",
            buildCookie(properties.getAccessCookie(), accessToken,
                resolveMaxAge(properties.getAccessMaxAge(), jwtConfig.getAccessExpireTime()), properties.getPath())
                .toString());
        response.addHeader("Set-Cookie",
            buildCookie(properties.getRefreshCookie(), refreshToken,
                resolveMaxAge(properties.getRefreshMaxAge(), jwtConfig.getRefreshExpireTime()),
                properties.getRefreshPath()).toString());
    }

    public void clearTokens(HttpServletResponse response) {
        if (!properties.isEnabled()) {
            return;
        }
        response.addHeader("Set-Cookie",
            buildCookie(properties.getAccessCookie(), "", 0, properties.getPath()).toString());
        response.addHeader("Set-Cookie",
            buildCookie(properties.getRefreshCookie(), "", 0, properties.getRefreshPath()).toString());
    }

    /** Reads the access token cookie, possibly null */
    public String readAccessToken(HttpServletRequest request) {
        return readCookie(request, properties.getAccessCookie());
    }

    /** Reads the refresh token cookie, possibly null */
    public String readRefreshToken(HttpServletRequest request) {
        return readCookie(request, properties.getRefreshCookie());
    }

    /**
     * Binds the QR subscription token to the browser that generated the code.
     * Session-scoped, HttpOnly and limited to /api/auth/qr; the value never reaches
     * JavaScript or a URL (and therefore the gateway access log).
     */
    public void writeQrSseCookie(HttpServletResponse response, String qrCodeId, String sseToken) {
        if (!properties.isEnabled() || !StringUtils.hasText(qrCodeId) || !StringUtils.hasText(sseToken)) {
            return;
        }
        response.addHeader("Set-Cookie", ResponseCookie.from(QR_SSE_COOKIE_PREFIX + qrCodeId, sseToken)
            .path(QR_SSE_COOKIE_PATH).httpOnly(true).sameSite(properties.getSameSite())
            .secure(properties.isSecure()).build().toString());
    }

    /** Reads the subscription token for a specific QR code, possibly null. */
    public String readQrSseCookie(HttpServletRequest request, String qrCodeId) {
        if (!StringUtils.hasText(qrCodeId)) {
            return null;
        }
        return readCookie(request, QR_SSE_COOKIE_PREFIX + qrCodeId);
    }

    private String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static long resolveMaxAge(Long overrideSeconds, Long ttlMillis) {
        if (overrideSeconds != null) {
            return overrideSeconds;
        }
        return ttlMillis != null ? TimeUnit.MILLISECONDS.toSeconds(ttlMillis) : 0;
    }

    private ResponseCookie buildCookie(String name, String value, long maxAgeSeconds, String path) {
        return ResponseCookie.from(name, value).path(path).maxAge(maxAgeSeconds).httpOnly(true)
            .sameSite(properties.getSameSite()).secure(properties.isSecure()).build();
    }

    private boolean hasCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return true;
            }
        }
        return false;
    }
}
