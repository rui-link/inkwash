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
package top.ruilink.inkwash.system;

/**
 * System module constants.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface SystemConsts {
    int USER_STATUS_DELETED = 5;
    int MENU_STATUS_ACTIVE = 1;
    int PERMISSION_STATUS_ACTIVE = 1;

    /**
     * 角色/用户组启用码，与 base 包 {@link top.ruilink.inkwash.base.enums.BaseStatus#ENABLE} 的
     * code 保持一致（评审 api P1-2：禁用角色/组不得授予任何权限）。
     */
    int ROLE_STATUS_ACTIVE = 1;
    int GROUP_STATUS_ACTIVE = 1;
}
