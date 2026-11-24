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
package top.ruilink.inkwash.security.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.consts.CharConsts;
import top.ruilink.inkwash.base.api.view.AccountView;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.base.support.mask.MaskUtil;
import top.ruilink.inkwash.security.adapter.SysUserDetails;
import top.ruilink.inkwash.security.adapter.SysUserDetailsService;
import top.ruilink.inkwash.security.jwt.JwtTokenConfig;
import top.ruilink.inkwash.security.jwt.JwtTokenProvider;
import top.ruilink.inkwash.security.service.TokenService;

/**
 * Token service implementation generating JWTs with JwtTokenProvider and
 * managing the token revocation list.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class TokenServiceImpl implements TokenService {

    private final JwtTokenProvider jwtTokenProvider;
    private final JwtTokenConfig jwtConfig;
    private final ObjectProvider<SysUserDetailsService> userDetailsService;
    private final CacheService cacheService;

    public TokenServiceImpl(JwtTokenProvider jwtTokenProvider, JwtTokenConfig jwtConfig,
        ObjectProvider<SysUserDetailsService> userDetailsService, CacheService cacheService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtConfig = jwtConfig;
        this.userDetailsService = userDetailsService;
        this.cacheService = cacheService;
    }

    /**
     * Generates an access token and a refresh token.
     */
    @Override
    public AccountView generateTokens(Long userId, String identity, Integer authType) {
        log.info("generateTokens called: userId={}, identity={}, authType={}", userId, MaskUtil.maskIdentity(identity),
            authType);

        // Build the full username as authType:identity
        String username = authType + ":" + identity;
        log.debug("username constructed: authType={}, identity={}", authType, MaskUtil.maskIdentity(identity));

        // Load the user details
        SysUserDetails userDetails = (SysUserDetails) userDetailsService.getObject().loadUserByUsername(username);
        log.info("userDetails loaded: {}", userDetails.getUsername());

        // Generate the tokens
        String jti = UUID.randomUUID().toString();
        String accessToken = jwtTokenProvider.generateAccessToken(userDetails, jti);
        String refreshToken = jwtTokenProvider.generateRefreshToken(username, jti, jti);
        registerFamily(userId, jti);
        registerAccessJti(userId, jti);
        registerFamilyAccessJti(jti, jti);
        log.info("tokens generated");

        // Build the return value using the real JWT expiry
        LocalDateTime expireTime = Instant.now().plusMillis(jwtConfig.getAccessExpireTime())
            .atZone(ZoneId.systemDefault()).toLocalDateTime();
        AccountView accountView = new AccountView();
        accountView.setUserId(userId);
        accountView.setIdentity(username);
        accountView.setCredential(accessToken + CharConsts.COLON + refreshToken);
        accountView.setExpireTime(expireTime);
        log.info("AccountView created with expireTime={}", expireTime);

        return accountView;
    }

    /**
     * Refreshes the access token.
     */
    @Override
    public AccountView refreshTokens(String refreshToken) {
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new BusinessException("error.auth.refresh_invalid");
        }

        Claims claims = jwtTokenProvider.parseToken(refreshToken);
        String jti = claims.get("jti", String.class);
        String fam = claims.get("fam", String.class);

        if (jti == null || fam == null) {
            throw new BusinessException("error.auth.refresh_malformed");
        }

        if (cacheService.containsKey("jwt:revoked:" + fam)) {
            throw new BusinessException("error.auth.token_expired");
        }
        if (!cacheService.putIfAbsent("jwt:consumed:" + jti, fam, refreshTokenTtl())) {
            cacheService.put("jwt:revoked:" + fam, true, refreshTokenTtl());
            revokeFamilyAccessJtis(fam);
            cacheService.delete("jwt:consumed:" + jti);
            log.warn("检测到刷新令牌重用，已撤销令牌家族 fam={}", fam);
            throw new BusinessException("error.auth.token_reuse_detected");
        }

        String username = claims.getSubject();
        SysUserDetails userDetails = (SysUserDetails) userDetailsService.getObject().loadUserByUsername(username);

        String newJti = UUID.randomUUID().toString();
        String newAccessToken = jwtTokenProvider.generateAccessToken(userDetails, newJti);
        String newRefreshToken = jwtTokenProvider.generateRefreshToken(username, newJti, fam);
        // 轮换同样要登记家族与活跃 jti，否则 revokeAllForUser 会漏吊销（P2-8）
        registerFamily(userDetails.getUser().getId(), fam);
        registerAccessJti(userDetails.getUser().getId(), newJti);
        registerFamilyAccessJti(fam, newJti);

        LocalDateTime expireTime = Instant.now().plusMillis(jwtConfig.getAccessExpireTime())
            .atZone(ZoneId.systemDefault()).toLocalDateTime();
        AccountView accountView = new AccountView();
        accountView.setUserId(userDetails.getUser().getId());
        accountView.setIdentity(username);
        accountView.setCredential(newAccessToken + CharConsts.COLON + newRefreshToken);
        accountView.setExpireTime(expireTime);

        log.debug("刷新令牌成功, username={}", username);
        return accountView;
    }

    /**
     * Revokes a token by adding it to the blacklist.
     */
    @Override
    public void revokeToken(String accessToken) {
        if (accessToken == null)
            return;
        try {
            Long userId = jwtTokenProvider.extractUserId(accessToken);
            long expiration = jwtTokenProvider.parseToken(accessToken).getExpiration().getTime();
            long ttlMs = expiration - System.currentTimeMillis();
            if (ttlMs > 0) {
                cacheService.put("jwt:blacklist:" + accessToken, expiration, Duration.ofMillis(ttlMs));
            }
            log.info("令牌已撤销, userId={}", userId);
        } catch (Exception e) {
            log.warn("撤销令牌失败: {}", e.getMessage(), e);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void revokeFamily(String refreshToken) {
        if (refreshToken == null)
            return;
        try {
            String fam = jwtTokenProvider.parseToken(refreshToken).get("fam", String.class);
            if (fam == null) {
                return;
            }
            cacheService.put("jwt:revoked:" + fam, true, refreshTokenTtl());
            revokeFamilyAccessJtis(fam);
            log.info("令牌家族已吊销, fam={}", fam);
        } catch (Exception e) {
            log.warn("撤销令牌家族失败: {}", e.getMessage());
        }
    }

    /**
     * 重放检测标记的存活时长。
     *
     * @return 保留期，至少为 1 小时，防止配置被误设为极小值
     */
    private Duration refreshTokenTtl() {
        long configured = jwtConfig.getRefreshExpireTime() == null ? 0L : jwtConfig.getRefreshExpireTime();
        return Duration.ofMillis(Math.max(configured, Duration.ofHours(1).toMillis()));
    }

    /**
     * Checks whether a token has been revoked.
     */
    @Override
    public boolean isTokenRevoked(String token) {
        if (token == null)
            return false;
        if (cacheService.containsKey("jwt:blacklist:" + token)) {
            return true;
        }
        try {
            String jti = jwtTokenProvider.parseToken(token).get("jti", String.class);
            if (jti != null && cacheService.containsKey("jwt:revoked-jti:" + jti)) {
                return true;
            }
        } catch (Exception e) {
            // 不是 JWT（无法解析）——只按原始黑名单判断
        }
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void revokeAllForUser(Long userId) {
        if (userId == null)
            return;
        try {
            int revoked = 0;
            for (String fam : cacheService.getSetMembers("jwt:user-fams:" + userId)) {
                cacheService.put("jwt:revoked:" + fam, true, refreshTokenTtl());
                revoked++;
            }
            for (String jti : cacheService.getSetMembers("jwt:active-jti:" + userId)) {
                cacheService.put("jwt:revoked-jti:" + jti, true, accessTokenTtl());
                revoked++;
            }
            log.info("已按用户全量吊销令牌, userId={}, count={}", userId, revoked);
        } catch (Exception e) {
            log.warn("按用户全量吊销失败: {}", e.getMessage(), e);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isAccessJtiRevoked(Long userId, String jti) {
        if (jti == null)
            return false;
        boolean revoked = cacheService.containsKey("jwt:revoked-jti:" + jti);
        if (revoked) {
            log.info("命中按用户吊销的 access jti, userId={}, jti={}", userId, jti);
        }
        return revoked;
    }

    /**
     * Appends the given id to a per-user index key ({@code jwt:user-fams:{userId}}
     * / {@code jwt:active-jti:{userId}}) via atomic set semantics so concurrent
     * logins cannot overwrite each other's entries, and {@code revokeAllForUser}
     * can walk the full index.
     */
    private void registerIndex(String key, String id, Duration ttl) {
        cacheService.addSetMember(key, id, ttl);
    }

    private void registerFamily(Long userId, String fam) {
        registerIndex("jwt:user-fams:" + userId, fam, refreshTokenTtl());
    }

    private void registerAccessJti(Long userId, String jti) {
        registerIndex("jwt:active-jti:" + userId, jti, accessTokenTtl());
    }

    private void registerFamilyAccessJti(String fam, String jti) {
        cacheService.addSetMember("jwt:fam-access-jtis:" + fam, jti, refreshTokenTtl());
    }

    private void revokeFamilyAccessJtis(String fam) {
        for (String jti : cacheService.getSetMembers("jwt:fam-access-jtis:" + fam)) {
            cacheService.put("jwt:revoked-jti:" + jti, true, accessTokenTtl());
        }
    }

    /** The access TTL, used for jti revocation entries (outlive payload use). */
    private Duration accessTokenTtl() {
        long configured = jwtConfig.getAccessExpireTime() == null ? 0L : jwtConfig.getAccessExpireTime();
        return Duration.ofMillis(Math.max(configured, Duration.ofMinutes(5).toMillis()));
    }

    /**
     * Extracts the user ID from a token.
     */
    @Override
    public Long extractUserId(String token) {
        try {
            return jwtTokenProvider.extractUserId(token);
        } catch (Exception e) {
            log.warn("提取用户ID失败: {}", e.getMessage());
            return null;
        }
    }

}
