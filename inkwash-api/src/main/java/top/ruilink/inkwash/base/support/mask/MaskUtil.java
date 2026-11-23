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
package top.ruilink.inkwash.base.support.mask;

/**
 * Personal-data masking for log lines.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class MaskUtil {

    private static final String MASK = "****";

    private MaskUtil() {
    }

    /**
     * Keeps the first three and last four characters. Shorter values are masked
     * entirely rather than printed as-is.
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isEmpty()) {
            return phone;
        }
        int length = phone.length();
        if (length <= 4) {
            return "*".repeat(length);
        }
        int head = Math.min(3, length - 4);
        return phone.substring(0, head) + MASK + phone.substring(length - 4);
    }

    /**
     * Keeps only the first two octets of an IPv4 address; anything that is not
     * two or more dot-separated parts is masked entirely.
     */
    public static String maskIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return ip;
        }
        String[] parts = ip.split("\\.");
        if (parts.length < 2) {
            return "*";
        }
        return parts[0] + "." + parts[1] + ".*.*";
    }

    /**
     * Keeps the first character of the local part plus the domain.
     */
    public static String maskEmail(String email) {
        if (email == null || email.isEmpty()) {
            return email;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.substring(0, 1) + "***" + email.substring(at);
    }

    /**
     * Masks a value whose shape is not known up front (a login identity may be a
     * phone number, an e-mail address or a plain user name).
     */
    public static String maskIdentity(String identity) {
        if (identity == null || identity.isEmpty()) {
            return identity;
        }
        if (identity.indexOf('@') > 0) {
            return maskEmail(identity);
        }
        if (identity.chars().allMatch(Character::isDigit)) {
            return maskPhone(identity);
        }
        int keep = identity.length() > 4 ? 2 : 1;
        return identity.substring(0, keep) + "***";
    }
}
