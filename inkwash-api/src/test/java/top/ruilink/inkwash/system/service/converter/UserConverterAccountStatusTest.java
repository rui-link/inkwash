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
package top.ruilink.inkwash.system.service.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.base.domain.AccountView;
import top.ruilink.inkwash.system.convert.UserConverter;
import top.ruilink.inkwash.system.domain.SysAccount;

/**
 * Account view status projection: the persisted credential status must survive,
 * regardless of whether the account has ever logged in.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("账户视图状态映射")
class UserConverterAccountStatusTest {

    @Test
    @DisplayName("已登录过的禁用账户仍显示 DISABLE")
    void toAccountViews_disabledButPreviouslyLoggedIn_keepsDisable() {
        SysAccount account = new SysAccount();
        account.setIdentity("alice");
        account.setStatus("DISABLE");
        account.setLoginTime(LocalDateTime.now().minusDays(1));

        List<AccountView> views = UserConverter.toAccountViews(List.of(account));

        assertEquals("DISABLE", views.get(0).getStatus());
    }

    @Test
    @DisplayName("从未登录的启用账户显示 ENABLE")
    void toAccountViews_enabledNeverLoggedIn_keepsEnable() {
        SysAccount account = new SysAccount();
        account.setIdentity("bob");
        account.setStatus("ENABLE");

        List<AccountView> views = UserConverter.toAccountViews(List.of(account));

        assertEquals("ENABLE", views.get(0).getStatus());
    }
}
