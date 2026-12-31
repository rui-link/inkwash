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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import top.ruilink.inkwash.base.support.file.api.query.FileQuery;
import top.ruilink.inkwash.base.support.file.api.view.FileView;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;
import top.ruilink.inkwash.base.support.file.service.FileUploadService;

/**
 * File listing and detail endpoints must not be reachable by every
 * authenticated user.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class FileControllerAuthorizationTest {

    @Mock
    private FileUploadService fileUploadService;

    @Mock
    private FileStorageService fileStorageService;

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (context != null) {
            context.close();
        }
    }

    @Test
    @DisplayName("只登录但没有 system:file:list 的用户不能枚举文件列表或读取详情")
    void listAndDetailRequireFileListAuthority() {
        authenticateWith("system:file:upload");
        FileController controller = proxiedController();

        assertThrows(AccessDeniedException.class, () -> controller.queryPage(new FileQuery()));
        assertThrows(AccessDeniedException.class, () -> controller.getById(1L));
        // id 是自增的，download 同样可枚举，必须一起收口
        assertThrows(AccessDeniedException.class, () -> controller.download(1L));
    }

    @Test
    @DisplayName("持有 system:file:list 时可以读取文件详情")
    void detailWithAuthorityPasses() {
        authenticateWith("system:file:list");
        when(fileUploadService.getById(1L)).thenReturn(new FileView());

        assertEquals(200, proxiedController().getById(1L).getStatusCode().value());
    }

    @Test
    @DisplayName("上传仍然只需要登录态：普通用户头像上传不受影响")
    void uploadStillRequiresOnlyAuthentication() {
        authenticateWith();
        FileController controller = proxiedController();

        // 缺 @PreAuthorize 之外的门槛时这里会抛 AccessDeniedException；只要能走到
        // 服务调用就说明只校验 isAuthenticated()。服务返回 null 也足够。
        MockMultipartFile file = new MockMultipartFile("file",
            "a.png", "image/png", new byte[] { 1 });
        when(fileUploadService.upload(file, 2)).thenReturn(null);

        controller.upload(file, 2);
    }

    @Test
    @DisplayName("下载头由 ContentDisposition 构造：引号/中文文件名不会破坏头值")
    void downloadHeader_UsesContentDispositionBuilder() {
        authenticateWith("system:file:list");
        FileView view = new FileView();
        view.setId(1L);
        view.setFileKey("2026-11/public/k.png");
        view.setOriginalName("报告\"final\".png");
        when(fileUploadService.getById(1L)).thenReturn(view);

        ResponseEntity<StreamingResponseBody> response = proxiedController().download(1L);

        String header = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertTrue(header.startsWith("attachment;"), "必须仍是附件下载: " + header);
        // 非 ASCII 文件名走 RFC 5987 的 filename*，原始引号不会截断头值
        assertTrue(header.contains("filename*=UTF-8''"), "文件名必须编码后写入 filename*: " + header);
    }

    private FileController proxiedController() {
        context = new AnnotationConfigApplicationContext();
        context.registerBean(FileController.class, () -> new FileController(fileUploadService, fileStorageService));
        context.register(MethodSecurityConfig.class);
        context.refresh();
        return context.getBean(FileController.class);
    }

    private static void authenticateWith(String... authorities) {
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken("tester", "n/a", authorities));
    }

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }
}
