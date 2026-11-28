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
package top.ruilink.inkwash.security.adapter;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import top.ruilink.inkwash.base.service.CacheService;

/**
 * Single-use QR code login ticket, following the H-FS-3 authorization code
 * pattern.
 *
 * <p>
 * The ticket lets the QR desktop client redeem across pages: it is bound to the
 * credential of the qrCodeId when issued, lives for 30 seconds and is redeemed
 * atomically exactly once. State lives in {@link CacheService}, so the client
 * may redeem on any instance, not only the one that confirmed the login.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Service
public class QrTicketService {

    public static final long DEFAULT_TTL_SECONDS = 30;

    static final String TICKET_PREFIX = "auth:qr:ticket:";

    static final String ISSUED_PREFIX = "auth:qr:issued:";

    private static final int ISSUE_ATTEMPTS = 3;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final CacheService cacheService;
    private final long ttlSeconds;

    @Autowired
    public QrTicketService(CacheService cacheService) {
        this(cacheService, DEFAULT_TTL_SECONDS);
    }

    public QrTicketService(CacheService cacheService, long ttlSeconds) {
        this.cacheService = cacheService;
        this.ttlSeconds = ttlSeconds;
    }

    /**
     * Issues a single-use ticket for a QR code. The same qrCodeId with an unrotated
     * credential returns the ticket already issued, while a rotated credential
     * issues a new one. The qrCodeId-to-ticket mapping is claimed with SET NX, so
     * two instances confirming at the same moment cannot mint two live tickets.
     */
    public String issue(String qrCodeId, String credential) {
        if (qrCodeId == null || credential == null) {
            throw new IllegalArgumentException("qrCodeId and credential are required");
        }
        String issuedKey = ISSUED_PREFIX + qrCodeId;
        Duration ttl = ttl();

        for (int attempt = 0; attempt < ISSUE_ATTEMPTS; attempt++) {
            String existing = cacheService.getEntry(issuedKey, String.class);
            if (existing != null) {
                Ticket current = cacheService.getEntry(TICKET_PREFIX + existing, Ticket.class);
                if (current != null && !current.isExpired() && credential.equals(current.credential())) {
                    cacheService.putEntry(TICKET_PREFIX + existing, current, ttl);
                    cacheService.putEntry(issuedKey, existing, ttl);
                    return existing;
                }
                String claimed = cacheService.getAndRemove(issuedKey, String.class);
                if (claimed != null && claimed.equals(existing)) {
                    cacheService.delete(TICKET_PREFIX + claimed);
                }
                continue;
            }
            String ticket = randomTicket();
            Ticket ticketValue = new Ticket(qrCodeId, credential, expiresAt());
            cacheService.putEntry(TICKET_PREFIX + ticket, ticketValue, ttl);
            if (cacheService.putIfAbsent(issuedKey, ticket, ttl)) {
                return ticket;
            }
            cacheService.delete(TICKET_PREFIX + ticket);
            String winner = cacheService.getEntry(issuedKey, String.class);
            if (winner != null) {
                Ticket winnerTicket = cacheService.getEntry(TICKET_PREFIX + winner, Ticket.class);
                if (winnerTicket != null && !winnerTicket.isExpired()
                    && credential.equals(winnerTicket.credential())) {
                    return winner;
                }
            }
        }
        throw new IllegalStateException("Unable to issue QR ticket for " + qrCodeId);
    }

    /**
     * Atomic single redemption. The ticket information carrying the credential is
     * returned and then deleted immediately; an invalid, expired or already reused
     * ticket returns null.
     */
    public Ticket exchange(String ticket) {
        if (ticket == null) {
            return null;
        }
        Ticket consumed = cacheService.getAndRemove(TICKET_PREFIX + ticket, Ticket.class);
        if (consumed == null) {
            return null;
        }
        String issuedKey = ISSUED_PREFIX + consumed.qrCodeId();
        if (ticket.equals(cacheService.getEntry(issuedKey, String.class))) {
            cacheService.delete(issuedKey);
        }
        return consumed.isExpired() ? null : consumed;
    }

    private Duration ttl() {
        // A non-positive ticket window is logically expired at once, but the
        // backend still needs a real TTL so the key cannot live forever.
        return Duration.ofSeconds(Math.max(1, ttlSeconds));
    }

    private long expiresAt() {
        return System.currentTimeMillis() + ttlSeconds * 1000;
    }

    private static String randomTicket() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    public record Ticket(String qrCodeId, String credential, long expiredAt) {
        public boolean isExpired() {
            return System.currentTimeMillis() >= expiredAt;
        }
    }
}
