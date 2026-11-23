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

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.advice.ProblemDetailWriter;
import top.ruilink.inkwash.base.support.i18n.LocaleUtil;
import top.ruilink.inkwash.base.support.mask.MaskUtil;

import tools.jackson.databind.json.JsonMapper;

/**
 * Per-IP rate limiting for anonymous-reachable authentication endpoints.
 * Runs before the security filter chain so throttled
 * clients never reach credential verification.
 *
 * <p>Response is RFC 9457 ProblemDetail with a {@code Retry-After} header.</p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final String LOGIN_PATTERN = "/api/auth/login";
    private static final String QR_PATTERN = "/api/auth/qr/**";

    /** POST endpoints gated by the {@code codeIp} quota (code sending / registration). */
    private static final String[] CODE_POST_PATTERNS = { "/api/auth/sms/code", "/api/auth/register",
        "/api/auth/register/**", "/api/profile/email/code" };

    private final RateLimiterService rateLimiterService;
    private final RateLimitProperties properties;
    private final JsonMapper jsonMapper;

    public AuthRateLimitFilter(RateLimiterService rateLimiterService, RateLimitProperties properties,
        JsonMapper jsonMapper) {
        this.rateLimiterService = rateLimiterService;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return true;
        }
        String method = request.getMethod();
        String path = request.getRequestURI();
        if ("GET".equalsIgnoreCase(method)) {
            return !MATCHER.match(QR_PATTERN, path);
        }
        if (!"POST".equalsIgnoreCase(method)) {
            return true;
        }
        return !(MATCHER.match(LOGIN_PATTERN, path) || MATCHER.match(QR_PATTERN, path) || matchesAnyCodePost(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String path = request.getRequestURI();
        RateLimitProperties.Limit limit;
        String bucketType;
        if (MATCHER.match(QR_PATTERN, path)) {
            limit = properties.getQrIp();
            bucketType = "qr-ip";
        } else if (MATCHER.match(LOGIN_PATTERN, path)) {
            limit = properties.getLoginIp();
            bucketType = "login-ip";
        } else {
            limit = properties.getCodeIp();
            bucketType = "code-ip";
        }
        String ip = clientIp(request);

        boolean allowed = rateLimiterService.tryConsume("rl:" + bucketType + ":" + ip, limit.getCount(),
            limit.getDurationSeconds());
        if (allowed) {
            chain.doFilter(request, response);
            return;
        }

        log.warn("Rate limit exceeded: type={}, ip={}, path={}", bucketType, MaskUtil.maskIp(ip), path);
        response.setHeader("Retry-After", String.valueOf(limit.getDurationSeconds()));
        ProblemDetailWriter.write(response, HttpStatus.TOO_MANY_REQUESTS,
            LocaleUtil.getValue("error.ratelimit.exceeded"),
            Map.of("messageKey", "error.ratelimit.exceeded"), jsonMapper);
    }

    private boolean matchesAnyCodePost(String path) {
        for (String pattern : CODE_POST_PATTERNS) {
            if (MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private String clientIp(HttpServletRequest request) {
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
