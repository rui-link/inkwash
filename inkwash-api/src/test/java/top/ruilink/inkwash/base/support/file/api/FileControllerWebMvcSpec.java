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
package top.ruilink.inkwash.base.support.file.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import top.ruilink.inkwash.base.api.WebMvcSliceSupport;
import top.ruilink.inkwash.base.support.file.api.view.FileView;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;
import top.ruilink.inkwash.base.support.file.service.FileUploadService;

/**
 * File metadata endpoints through the production security chain.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@WebMvcTest(FileController.class)
class FileControllerWebMvcSpec extends WebMvcSliceSupport {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileUploadService fileUploadService;

    @MockitoBean
    private FileStorageService fileStorageService;

    @Test
    @DisplayName("拥有文件列表权限时可以读取文件元数据")
    @WithMockUser(authorities = "system:file:list")
    void getByIdWithAuthorityReturnsOk() throws Exception {
        FileView view = new FileView();
        view.setId(1L);
        when(fileUploadService.getById(1L)).thenReturn(view);

        mockMvc.perform(get("/api/support/file/1")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("缺少文件列表权限时 @PreAuthorize 返回 403")
    @WithMockUser(authorities = "system:file:delete")
    void getByIdWithoutAuthorityReturnsForbidden() throws Exception {
        mockMvc.perform(get("/api/support/file/1")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("非法路径参数返回 400 且响应是 ProblemDetail")
    @WithMockUser(authorities = "system:file:list")
    void getByIdWithMalformedIdReturnsProblemDetail() throws Exception {
        mockMvc.perform(get("/api/support/file/not-a-number")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.type").exists());
    }
}
