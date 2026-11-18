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
package top.ruilink.inkwash.base.config;

import java.text.SimpleDateFormat;
import java.util.TimeZone;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;

/**
 * Global {@code JsonMapper} behavior, kept in code on purpose: these are
 * product-level serialization contracts, not deployment tuning, so they
 * should not be sprinkled across YAML files.
 *
 * <ul>
 * <li>unknown request properties are ignored instead of failing, and
 * empty-bean serialization does not blow up.</li>
 * <li>null properties are omitted from responses.</li>
 * <li>{@code java.util.Date} renders as {@code yyyy-MM-dd HH:mm:ss} in
 * Asia/Shanghai; {@code java.time} types (LocalDateTime etc.) keep their
 * ISO-8601 rendering, which the frontend dayjs parses as-is.</li>
 * </ul>
 *
 * <p>Implemented as a {@link JsonMapperBuilderCustomizer} so Spring Boot keeps
 * building the {@code JsonMapper} bean itself and every consumer that injects
 * it sees the exact same behavior.</p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Configuration
public class JacksonConfig {

    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    private static final TimeZone TIME_ZONE = TimeZone.getTimeZone("Asia/Shanghai");

    @Bean
    public JsonMapperBuilderCustomizer inkwashJsonCustomizer() {
        return builder -> builder.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .defaultDateFormat(new SimpleDateFormat(DATE_FORMAT))
            .defaultTimeZone(TIME_ZONE)
            .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL));
    }
}
