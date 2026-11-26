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
package top.ruilink.inkwash.base.advice;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes {@link ProblemDetail} bodies directly to the servlet response for
 * code paths outside controller advice (filters and interceptors), keeping
 * the RFC 9457 contract identical to {@link GlobalExceptionHandler}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class ProblemDetailBuilder {

    private ProblemDetailBuilder() {
    }

    /**
     * Serialize a ProblemDetail (with optional extension properties) and write it
     * as application/problem+json.
     */
    public static void write(HttpServletResponse response, HttpStatus status, String detail,
        Map<String, Object> properties, JsonMapper mapper) throws IOException {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create("about:blank"));
        pd.setTitle(status.getReasonPhrase());
        pd.setProperty("timestamp", LocalDateTime.now().toString());
        if (properties != null) {
            properties.forEach(pd::setProperty);
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(mapper.writeValueAsString(pd));
    }
}
