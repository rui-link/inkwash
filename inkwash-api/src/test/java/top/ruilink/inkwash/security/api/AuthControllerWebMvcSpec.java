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
package top.ruilink.inkwash.security.api;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import top.ruilink.inkwash.base.api.WebMvcSliceSupport;
import top.ruilink.inkwash.security.api.view.CaptchaView;
import top.ruilink.inkwash.security.service.AuthService;
import top.ruilink.inkwash.security.service.impl.QrTicketService;

/**
 * Authentication endpoints through the production security chain: the anonymous
 * surface must stay reachable, malformed payloads must surface as ProblemDetail,
 * and {@code /me} must not leak to anonymous callers.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@WebMvcTest(AuthController.class)
class AuthControllerWebMvcSpec extends WebMvcSliceSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private QrTicketService qrTicketService;

    @Test
    @DisplayName("验证码接口保持匿名可访问")
    void captchaIsAnonymous() throws Exception {
        when(authService.getCaptcha()).thenReturn(new CaptchaView());

        mockMvc.perform(get("/api/auth/captcha")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("登录请求体非法时返回 400 ProblemDetail")
    void loginWithMalformedBodyReturnsProblemDetail() throws Exception {
        mockMvc
            .perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"authType\":1}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.type").exists());
    }

    @Test
    @DisplayName("匿名访问 /me 返回 401")
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }
}
