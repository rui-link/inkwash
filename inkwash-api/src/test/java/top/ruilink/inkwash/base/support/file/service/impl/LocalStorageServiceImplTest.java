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
package top.ruilink.inkwash.base.support.file.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.support.file.config.FileStorageProperties;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;

/**
 * The local file storage must refuse any key that escapes the upload root.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("本地存储拒绝越出上传目录的路径穿越")
class LocalStorageServiceImplTest {

    @TempDir
    Path tempDir;

    private FileStorageService storage(String uploadPath) {
        FileStorageProperties properties = new FileStorageProperties();
        properties.getLocal().setUploadPath(uploadPath);
        properties.getLocal().setUrlPrefix("/uploads/");
        LocalStorageServiceImpl service = new LocalStorageServiceImpl(properties);
        service.init();
        return service;
    }

    private FileStorageService storage() {
        return storage(tempDir.toString());
    }

    @Test
    @DisplayName("download 拒绝 ../ 穿越键")
    void download_TraversalKey_Throws() throws Exception {
        Path outside = tempDir.getParent().resolve("storage-test-secret.txt");
        Files.writeString(outside, "top secret", StandardCharsets.UTF_8);

        assertThrows(BusinessException.class, () -> storage().download("../" + outside.getFileName()));
    }

    @Test
    @DisplayName("downloadStream 与 delete 同样拒绝穿越键")
    void downloadStreamAndDelete_TraversalKey_Throws() throws Exception {
        Path outside = tempDir.getParent().resolve("storage-test-outside.txt");
        Files.writeString(outside, "x", StandardCharsets.UTF_8);

        assertThrows(BusinessException.class, () -> storage().downloadStream("../" + outside.getFileName()));
        assertThrows(BusinessException.class, () -> storage().delete("../" + outside.getFileName()));
    }

    @Test
    @DisplayName("upload 的子目录参数同样不得穿越")
    void upload_TraversalSubPath_Throws() {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain",
            "hi".getBytes(StandardCharsets.UTF_8));

        assertThrows(BusinessException.class, () -> storage().upload(file, "../../evil", "txt"));
    }

    @Test
    @DisplayName("存储层只使用调用方已校验的扩展名，不再自己解析原始文件名")
    void upload_UsesProvidedExtensionNotOriginalName() {
        MockMultipartFile file = new MockMultipartFile("file", "a.PNG", "image/png",
            "png!".getBytes(StandardCharsets.UTF_8));

        FileStorageService.UploadResult result = storage().upload(file, "avatars", "png");

        assertEquals(".png", result.fileKey().substring(result.fileKey().lastIndexOf('.')));
    }

    @Test
    @DisplayName("空扩展名不产生以点结尾的文件键")
    void upload_EmptyExtension_NoTrailingDot() {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain",
            "hi".getBytes(StandardCharsets.UTF_8));

        FileStorageService.UploadResult result = storage().upload(file, "public", "");

        assertEquals(-1, result.fileKey().lastIndexOf('.'));
    }

    @Test
    @DisplayName("正常键与子目录仍然可用（回归）")
    void legitKeys_StillWork() {
        FileStorageService storage = storage();
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png",
            "png!".getBytes(StandardCharsets.UTF_8));

        FileStorageService.UploadResult result = assertDoesNotThrow(() -> storage.upload(file, "avatars", "png"));

        assertEquals("png!", new String(storage.download(result.fileKey()), StandardCharsets.UTF_8));
        assertDoesNotThrow(() -> storage.downloadStream(result.fileKey()).close());
        assertDoesNotThrow(() -> storage.delete(result.fileKey()));
    }

    @Test
    @DisplayName("非规范上传路径下删除最后一个文件不得越界删除根目录")
    void delete_UnnormalizedBase_StopsAtUploadRoot() throws Exception {
        String unnormalized = tempDir.resolve(".").resolve("uploads").toString();
        FileStorageService storage = storage(unnormalized);
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png",
            "png!".getBytes(StandardCharsets.UTF_8));
        FileStorageService.UploadResult result = storage.upload(file, "avatars", "png");

        Path root = Path.of(unnormalized).toAbsolutePath().normalize();
        Path nestedDir = root.resolve(result.fileKey()).getParent();
        assertTrue(Files.isDirectory(root));
        assertTrue(Files.exists(nestedDir));

        storage.delete(result.fileKey());

        assertTrue(Files.isDirectory(root), "upload root must survive deleting its last file");
        assertFalse(Files.exists(nestedDir), "empty date/subfolder should still be cleaned up");
    }
}
