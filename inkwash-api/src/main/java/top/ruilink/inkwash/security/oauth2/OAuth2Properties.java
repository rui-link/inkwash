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
package top.ruilink.inkwash.security.oauth2;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Custom OAuth2 configuration. GitHub credentials are managed by Spring
 * Security via spring.security.oauth2.client. Only custom fields not covered by
 * Spring Security are kept here.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "auth.oauth2")
public class OAuth2Properties {
    @NotBlank
    private String callbackBaseUrl = "http://localhost:9090";
}
