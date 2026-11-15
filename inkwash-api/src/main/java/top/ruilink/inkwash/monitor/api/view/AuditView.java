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
package top.ruilink.inkwash.monitor.api.view;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

@Data

/**
 * Audit dashboard response view.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public class AuditView {
    private String systemHealth;
    private List<String> activeProfiles;
    private long uptime;
    private MemoryUsage heapMemory;
    private List<LoginSummary> recentLogins;
    private List<JournalSummary> recentOperations;

    @Data
    public static class MemoryUsage {
        private long used;
        private long max;
        private long committed;
    }

    @Data
    public static class LoginSummary {
        private Long id;
        private String identity;
        private String status;
        private LocalDateTime loginTime;
    }

    @Data
    public static class JournalSummary {
        private Long id;
        private String operation;
        private String url;
        private Integer result;
        private Long duration;
        private LocalDateTime createTime;
    }
}
