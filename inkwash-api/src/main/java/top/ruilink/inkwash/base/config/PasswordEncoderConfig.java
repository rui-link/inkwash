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

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Standalone password encoder bean.
 *
 * <p>
 * Kept out of {@code SecurityConfig} to break the constructor cycle
 * {@code SecurityConfig -> JwtAuthenticationFilter -> SysUserDetailsService ->
 * UserServiceImpl -> PasswordResetServiceImpl -> CryptoUtil -> PasswordEncoder}.
 * {@code CryptoUtil} lives in the base layer, so its collaborator must not be
 * owned by the web security chain configuration.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
