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
package top.ruilink.inkwash.security.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import top.ruilink.inkwash.security.guard.AuthRateLimitFilter;

/**
 * Stops Spring Boot from registering {@link AuthRateLimitFilter} twice: the
 * bean is a servlet {@code Filter}, so Boot would add it to the global chain
 * as well as the security chain where {@code SecurityConfig} places it with
 * {@code addFilterBefore}. Mirrors {@code OriginCheckCsrfConfig}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Configuration
public class RateLimitConfig {

    @Bean
    public FilterRegistrationBean<AuthRateLimitFilter> authRateLimitFilterRegistration(
        AuthRateLimitFilter authRateLimitFilter) {
        FilterRegistrationBean<AuthRateLimitFilter> registration = new FilterRegistrationBean<>(
            authRateLimitFilter);
        registration.setEnabled(false);
        return registration;
    }
}
