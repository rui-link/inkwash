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
package top.ruilink.inkwash.monitor.service;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import top.ruilink.inkwash.monitor.mapper.LoginInfoMapper;
import top.ruilink.inkwash.monitor.service.impl.LoginInfoServiceImpl;

/**
 * Batch deletion guard for login trails: an empty id list must not reach
 * MyBatis.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("登录日志批量删除")
class LoginInfoServiceTest {

    @Mock
    private LoginInfoMapper loginInfoMapper;

    @InjectMocks
    private LoginInfoServiceImpl loginInfoService;

    @Test
    @DisplayName("空列表直接返回，不调用 mapper")
    void deleteByIds_empty_skipsMapper() {
        loginInfoService.deleteByIds(List.of());

        verify(loginInfoMapper, never()).deleteByIds(ArgumentMatchers.anyList());
    }

    @Test
    @DisplayName("null 直接返回，不调用 mapper")
    void deleteByIds_null_skipsMapper() {
        loginInfoService.deleteByIds(null);

        verify(loginInfoMapper, never()).deleteByIds(ArgumentMatchers.anyList());
    }

    @Test
    @DisplayName("非空列表透传给 mapper")
    void deleteByIds_nonEmpty_delegates() {
        loginInfoService.deleteByIds(List.of(1L, 2L));

        verify(loginInfoMapper).deleteByIds(List.of(1L, 2L));
    }
}
