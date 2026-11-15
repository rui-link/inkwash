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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import top.ruilink.inkwash.base.enums.BaseStatus;

/**
 * Category request payload.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Data
public class CategoryParam {
    /**
     * Sole validation group: this Param has no create/update differences (D-20).
     *
     * <p>
     * Declared explicitly so that "no differences" becomes a stated fact rather
     * than an ambiguous absence of grouping. Constraints on this class carry no
     * {@code groups} attribute and therefore belong to
     * {@code jakarta.validation.groups.Default}, of which this interface is a
     * subtype, so both {@code @Valid} and
     * {@code @Validated(CategoryParam.Default.class)} validate every constraint
     * declared here.
     *
     * <p>
     * The supertype is fully qualified because the simple name {@code Default}
     * would shadow the {@code jakarta.validation.groups.Default} import inside this
     * class body.
     */
    public interface Default extends jakarta.validation.groups.Default {
    }

    private Integer parentId;

    @NotBlank(message = "类别名字不能为空")
    @Size(min = 1, max = 60, message = "名字长度必须在1-60之间")
    private String name;

    @Size(max = 60, message = "Slug长度不能超过60")
    private String slug;

    private BaseStatus status;

    @Size(max = 240, message = "描述长度不能超过240")
    private String remark;
}
