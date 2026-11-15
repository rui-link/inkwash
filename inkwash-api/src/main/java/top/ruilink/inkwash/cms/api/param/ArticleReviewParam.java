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
package top.ruilink.inkwash.cms.api.param;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Article review decision payload
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
public class ArticleReviewParam {

    @NotNull(message = "审核结论不能为空")
    private Boolean approved;

    /**
     * Reviewer opinion addressed to the author, bounded to match the
     * {@code cms_article.opinion VARCHAR(240)} column.
     */
    @Size(max = 240, message = "审核意见长度不能超过240")
    private String opinion;
}
