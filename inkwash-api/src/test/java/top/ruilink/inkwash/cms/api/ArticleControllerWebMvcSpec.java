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
package top.ruilink.inkwash.cms.api;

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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import top.ruilink.inkwash.base.api.WebMvcSliceSupport;
import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.cms.service.ArticleService;
import top.ruilink.inkwash.cms.service.CommentService;
import top.ruilink.inkwash.cms.service.InteractionService;

/**
 * Article endpoints through the production security chain, covering both the
 * anonymous read surface and the guarded write surface.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@WebMvcTest(ArticleController.class)
class ArticleControllerWebMvcSpec extends WebMvcSliceSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ArticleService articleService;

    @MockitoBean
    private CommentService commentService;

    @MockitoBean
    private InteractionService interactionService;

    @Test
    @DisplayName("公开文章列表允许匿名访问")
    void listPublishedArticlesAllowsAnonymous() throws Exception {
        when(articleService.listPublish(1, 20)).thenReturn(new PageResult<>());

        mockMvc.perform(get("/api/cms/articles")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("缺少创建权限时 @PreAuthorize 返回 403")
    @WithMockUser(authorities = "cms:article:query")
    void createArticleWithoutAuthorityReturnsForbidden() throws Exception {
        mockMvc
            .perform(post("/api/cms/articles").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"标题\",\"content\":\"正文\",\"categoryId\":1}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("非法请求体返回 400 且响应是 ProblemDetail")
    @WithMockUser(authorities = "cms:article:create")
    void createArticleWithInvalidBodyReturnsProblemDetail() throws Exception {
        mockMvc
            .perform(post("/api/cms/articles").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\",\"content\":\"\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.type").exists());
    }
}
