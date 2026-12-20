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
package top.ruilink.inkwash.security.license;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.advice.ProblemDetailBuilder;
import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

import tools.jackson.databind.json.JsonMapper;

/**
 * License Interceptor Validates license on protected endpoints
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class LicenseInterceptor implements HandlerInterceptor {

    private final LicenseValidator licenseValidator;
    private final TierService tierService;
    private final LicenseProperties licenseConfig;
    private final JsonMapper jsonMapper;
    private final CacheService cacheService;

    /**
     * Machine code derived once from the shared hardware fingerprint
     * ({@link HardwareFingerprinter}), the same value the cmd tool binds for
     * machine-bound licenses. Computed once at bean construction.
     */
    private final String machineCode = HardwareFingerprinter.machineCode();

    /**
     * Paths that don't require license validation (public APIs) - loaded from
     * config
     */
    private List<String> excludedPaths;

    /**
     * Whether the successful signature result is cached for this machine. Only
     * successes are cached, so a present entry always means "signature valid".
     */
    boolean signatureCached() {
        return cacheService.containsKey(sigCacheKey());
    }

    /**
     * TTL of a cached positive verification result, bounded by the license's
     * remaining validity so a renewal/expiry cannot be masked for up to
     * {@code license.cache-ttl-minutes}. Returns zero when the license is already
     * expired or expires immediately, telling the caller not to cache it.
     */
    Duration cacheTtl(LocalDateTime expirationDate) {
        Duration configured = getCacheTtl();
        if (expirationDate == null) {
            return configured;
        }
        Duration remaining = Duration.between(LocalDateTime.now(), expirationDate);
        if (remaining.isNegative() || remaining.isZero()) {
            return Duration.ZERO;
        }
        return remaining.compareTo(configured) < 0 ? remaining : configured;
    }

    /**
     * Public-read prefix mirroring SecurityConfig: {@code GET /api/cms/articles}
     * and {@code GET /api/cms/articles/**} are permitAll for portal browsing, but
     * every other method under it is authenticated admin CRUD and must therefore
     * still pass license validation.
     */
    private static final String CMS_ARTICLES_PREFIX = "/api/cms/articles";

    /**
     * Paths that require license validation (admin APIs only)
     */
    private static final String ADMIN_API_PREFIX = "/api/";

    /**
     * Module to path mapping (module name -> path prefix)
     */
    private static final Map<String, String> MODULE_PATHS = Map.of("system", "/api/system/", "cms", "/api/cms/",
        "monitor", "/api/monitor/");

    public LicenseInterceptor(LicenseValidator licenseValidator, TierService tierService, LicenseProperties licenseConfig,
        JsonMapper jsonMapper, CacheService cacheService) {
        this.licenseValidator = licenseValidator;
        this.tierService = tierService;
        this.licenseConfig = licenseConfig;
        this.jsonMapper = jsonMapper;
        this.cacheService = cacheService;
        // The fingerprint is a stable per-host identifier: useful when diagnosing a
        // licence
        // mismatch, but it is not an event worth recording on every boot, and shipping
        // it to
        // a log aggregator would persist a machine identity. DEBUG keeps it available
        // for
        // support without putting it in the default log stream.
        log.debug("License machine code (shared hardware fingerprint): {}", machineCode);
    }

    @PostConstruct
    public void init() {
        this.excludedPaths = licenseConfig.getExcludedPaths();
        log.info("Loaded {} license excluded paths from configuration", excludedPaths.size());
    }

    private Duration getCacheTtl() {
        return Duration.ofMinutes(licenseConfig.getCacheTtlMinutes());
    }

    private String sigCacheKey() {
        return "license_sig:" + machineCode;
    }

    private String tierCacheKey(String module) {
        return "license_tier:" + machineCode + ":" + (module != null ? module : "global");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
        throws Exception {
        String path = request.getRequestURI();

        if (isExcluded(request)) {
            return true;
        }

        if (!path.startsWith(ADMIN_API_PREFIX)) {
            log.debug("Non-admin API path, skipping license check: {}", path);
            return true;
        }

        String module = getModuleFromPath(path);

        // Only successful signatures are cached, but a cached entry must still be
        // checked against the license expiration date before it can authorize a call.
        SignatureCache cached = cacheService.getEntry(sigCacheKey(), SignatureCache.class);
        if (cached != null && cached.isExpired()) {
            cacheService.delete(sigCacheKey());
            cacheService.delete(tierCacheKey(module));
            cached = null;
        }
        if (cached != null) {
            if (cacheService.containsKey(tierCacheKey(module))) {
                log.debug("License and tier validated from cache for machineCode={}, module={}, path={}", machineCode,
                    module, path);
                return true;
            }
        }

        // Get and verify license (signature, machine binding and expiration)
        String licenseString = getLicenseFromConfig();
        if (licenseString == null || licenseString.trim().isEmpty()) {
            log.warn("No license found, rejecting request to: {}", path);
            sendLicenseError(response, "NO_LICENSE", LocaleUtil.getValue("error.license.no_license"));
            return false;
        }

        LicenseValidator.LicenseVerifyResult result = licenseValidator.verify(licenseString, machineCode);

        if (!result.isSuccess()) {
            log.warn("License validation failed for machineCode={}, path={}: {} - {}", machineCode, path,
                result.getStatus(), result.getMessage());
            sendLicenseError(response, result.getStatus().name(), result.getMessage());
            return false;
        }

        // Cache the successful signature result across instances, capped by the
        // license expiration so the cache cannot outlive the authorization.
        LocalDateTime expirationDate = result.getLicenseData() == null ? null
            : result.getLicenseData().getExpirationDate();
        Duration ttl = cacheTtl(expirationDate);
        if (!ttl.isZero()) {
            cacheService.putEntry(sigCacheKey(), new SignatureCache(result.getStatus().name(), expirationDate), ttl);
        }

        // Tier check runs on every request (but we cache the result)
        if (!checkTierAccess(request, response, path, result.getLicenseData(), ttl)) {
            return false;
        }

        log.debug("License and tier validated for machineCode={}, module={}, path={}", machineCode, module, path);
        return true;
    }

    /**
     * Check tier/module access for the request path
     */
    private boolean checkTierAccess(HttpServletRequest request, HttpServletResponse response, String path,
        LicenseData licenseData, Duration ttl) throws Exception {
        String module = getModuleFromPath(path);
        TierService.TierCheckResult tierResult = tierService.checkAccess(licenseData, module);

        // Only successes are cached so a lowered user count takes effect without
        // waiting out the TTL (no negative caching).
        if (tierResult.allowed() && !ttl.isZero()) {
            cacheService.putEntry(tierCacheKey(module),
                new TierCache(tierResult.currentUserCount(), tierResult.maxUsers(), tierResult.edition(),
                    tierResult.allowedModules()),
                ttl);
        }

        if (!tierResult.allowed()) {
            log.warn("Tier access denied: edition={}, module={}, exceeded={}", tierResult.edition(), module,
                tierResult.userLimitExceeded());
            sendTierExceededError(response, tierResult);
            return false;
        }
        return true;
    }

    /**
     * Get module name from path
     */
    private String getModuleFromPath(String path) {
        for (Map.Entry<String, String> entry : MODULE_PATHS.entrySet()) {
            if (path.startsWith(entry.getValue())) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * Check if path is excluded from license validation. The CMS article prefix is
     * narrowed to GET only (public portal browsing), mirroring SecurityConfig;
     * licensed/admin CRUD operations under it still require a valid license.
     */
    private boolean isExcluded(HttpServletRequest request) {
        String path = request.getRequestURI();
        boolean excluded = excludedPaths.stream().anyMatch(path::startsWith);
        if (excluded && path.startsWith(CMS_ARTICLES_PREFIX) && !HttpMethod.GET.matches(request.getMethod())) {
            return false;
        }
        return excluded;
    }

    /**
     * Get license from configuration In production, this should read from a secure
     * location
     */
    private String getLicenseFromConfig() {
        return licenseValidator.getConfiguredLicense();
    }

    /**
     * Send license error response with clear warning for admin pages 鈥?unified
     * to RFC 9457 ProblemDetail; the legacy
     * {@code code:40003} / {@code requireLicense} fields are kept as extension
     * properties so the frontend contract is unchanged.
     */
    private void sendLicenseError(HttpServletResponse response, String status, String message) throws Exception {
        String warningMessage = LicenseValidator.getWarningMessage(status, message);
        ProblemDetailBuilder.write(response, HttpStatus.FORBIDDEN, message, Map.ofEntries(
            Map.entry("code", 40003),
            Map.entry("requireLicense", true),
            Map.entry("status", status),
            Map.entry("warning", warningMessage)), jsonMapper);
    }

    /**
     * Send tier exceeded error response with detailed info 鈥?ProblemDetail, same
     * extension fields as before, i18n via LocaleUtil.
     */
    private void sendTierExceededError(HttpServletResponse response, TierService.TierCheckResult tierResult)
        throws Exception {
        String editionLabel = LicenseValidator.getEditionLabel(tierResult.edition());
        String message = LocaleUtil.getValue("error.license.tier_exceeded", (Object) editionLabel);
        ProblemDetailBuilder.write(response, HttpStatus.FORBIDDEN, message, Map.ofEntries(
            Map.entry("code", 40003),
            Map.entry("requireLicense", true),
            Map.entry("tierExceeded", true),
            Map.entry("edition", tierResult.edition()),
            Map.entry("currentUserCount", tierResult.currentUserCount()),
            Map.entry("maxUsers", tierResult.maxUsers()),
            Map.entry("allowedModules", tierResult.allowedModules()),
            Map.entry("warning", LocaleUtil.getValue("error.license.tier_exceeded_warning", (Object) editionLabel))),
            jsonMapper);
    }

    /**
     * Cached positive signature result with the license's expiration date, so a
     * cache hit cannot authorize a request after the license has expired. Failures
     * are never cached so a fixed license file recovers on the next request.
     */
    record SignatureCache(String status, LocalDateTime expirationDate) {
        @JsonCreator
        SignatureCache(@JsonProperty("status") String status,
            @JsonProperty("expirationDate") LocalDateTime expirationDate) {
            this.status = status;
            this.expirationDate = expirationDate;
        }

        boolean isExpired() {
            return expirationDate != null && !LocalDateTime.now().isBefore(expirationDate);
        }
    }

    /**
     * Cached positive tier result for one module.
     */
    record TierCache(int currentUserCount, Integer maxUsers, String edition, List<String> allowedModules) {
    }
}
