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
package top.ruilink.inkwash.cms.api.view;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;
import top.ruilink.inkwash.cms.enums.ArticleStatus;

/**
 * Dashboard summary response views tailored to each user role.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public class DashboardView {

    @Data
    public static class DashboardSummary {
        private long totalArticles;
        private long pendingReview;
        private long approved;
        private long rejected;
        private long published;
        private long totalUsers;
    }

    @Data
    public static class UserDashboard {
        private long myArticles;
        private long myComments;
        private long myFavorites;
        private long myAgrees;
        private long agreesReceived;
        private long favoritesReceived;
        private long commentsReceived;
    }

    @Data
    public static class EditorDashboard {
        private long pendingReview;
        private long approved;
        private long rejected;
        private List<ArticleSummary> recentArticles;
    }

    @Data
    public static class AdminDashboard {
        private long published;
        private long retracted;
        private long pendingPublish;
        private List<ArticleSummary> recentArticles;
    }

    @Data
    public static class ArticleSummary {
        private Long id;
        private String title;
        private ArticleStatus status;
        private LocalDateTime createTime;
    }
}
