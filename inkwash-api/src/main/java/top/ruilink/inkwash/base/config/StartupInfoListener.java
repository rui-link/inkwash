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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 启动横幅：应用完全就绪（ApplicationReadyEvent，晚于端口绑定）后输出
 * 端口、profile 与健康检查地址，部署后无需翻查启动日志即可确认状态。
 * 在 ApplicationReadyEvent 时端口才确定，因此不能用 @PostConstruct。
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Component
public class StartupInfoListener implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(StartupInfoListener.class);

    private final Environment env;

    public StartupInfoListener(Environment env) {
        this.env = env;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        String port = env.getProperty("local.server.port", "9080");
        String profiles = String.join(",", env.getActiveProfiles());
        log.info("Inkwash API is ready: profile=[{}], port={}, health=http://localhost:{}/actuator/health",
            profiles, port, port);
    }
}
