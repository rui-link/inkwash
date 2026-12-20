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
package top.ruilink.inkwash.security.guard;

import java.util.regex.Pattern;

import org.springframework.util.StringUtils;

/**
 * Markdown XSS protection utility used by {@link XssFilter}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class XssUtil {

    private XssUtil() {
    }

    // Matches script tags and their variants, case insensitively
    private static final Pattern SCRIPT_TAG_PATTERN = Pattern.compile("<script[^>]*>.*?</script>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    // Removes leftover script openers the paired matcher could not close.
    private static final Pattern SCRIPT_OPEN_TAG_PATTERN = Pattern.compile("<script[^>]*>",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    // Matches HTML event handler attributes such as onclick, onload and onerror
    private static final Pattern EVENT_HANDLER_PATTERN = Pattern.compile("\\son\\w+\\s*=", Pattern.CASE_INSENSITIVE);

    // Matches the javascript: scheme
    private static final Pattern JAVASCRIPT_PROTOCOL_PATTERN = Pattern.compile("javascript:\\s*",
        Pattern.CASE_INSENSITIVE);

    /**
     * Markdown XSS sanitisation that only removes executable scripts and leaves
     * everything else alone, since Markdown itself cannot run JS, so this only
     * strips embedded raw HTML script tags and event handlers.
     */
    public static String sanitizeMarkdown(String input) {
        if (!StringUtils.hasText(input)) {
            return input;
        }
        String result = SCRIPT_TAG_PATTERN.matcher(input).replaceAll("");
        result = SCRIPT_OPEN_TAG_PATTERN.matcher(result).replaceAll("");
        result = EVENT_HANDLER_PATTERN.matcher(result).replaceAll(" disabled-");
        result = JAVASCRIPT_PROTOCOL_PATTERN.matcher(result).replaceAll("disabled:");
        return result;
    }
}
