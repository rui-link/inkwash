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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.system.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import top.ruilink.inkwash.base.api.WebMvcSliceSupport;
import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.system.api.view.UserView;
import top.ruilink.inkwash.system.service.UserService;

/**
 * User admin endpoints through the production security chain.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@WebMvcTest(UserController.class)
class UserControllerWebMvcSpec extends WebMvcSliceSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    @DisplayName("拥有查询权限时可以列出用户")
    @WithMockUser(authorities = "system:user:query")
    void listUsersWithAuthorityReturnsOk() throws Exception {
        PageResult<UserView> page = new PageResult<>();
        page.setList(List.of());
        when(userService.pageSearch(any())).thenReturn(page);

        mockMvc.perform(get("/api/system/users")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("缺少创建权限时 @PreAuthorize 返回 403")
    @WithMockUser(authorities = "system:user:query")
    void createUserWithoutAuthorityReturnsForbidden() throws Exception {
        mockMvc
            .perform(post("/api/system/users").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"tester\",\"password\":\"secret123\",\"nickname\":\"Tester\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("非法请求体返回 400 且响应是 ProblemDetail")
    @WithMockUser(authorities = "system:user:create")
    void createUserWithInvalidBodyReturnsProblemDetail() throws Exception {
        mockMvc
            .perform(post("/api/system/users").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"ab\",\"password\":\"123\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.type").exists());
    }
}
