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

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Startup check that must hold in production: the MySQL datasource URL must
 * not disable TLS.
 */
@Slf4j
@Component
@Profile("prod")
public class ProdStartupGuard {

    private final String datasourceUrl;

    public ProdStartupGuard(@Value("${spring.datasource.url}") String datasourceUrl) {
        this.datasourceUrl = datasourceUrl;
    }

    @PostConstruct
    public void check() {
        if (datasourceUrl == null || datasourceUrl.toLowerCase(Locale.ROOT).contains("usessl=false")) {
            log.error("生产环境必须使用启用 TLS 的 MYSQL_URL，拒绝以明文连接启动");
            throw new IllegalStateException(
                "Refusing to start: spring.datasource.url must be set and must not disable TLS (useSSL=false).");
        }
    }
}
