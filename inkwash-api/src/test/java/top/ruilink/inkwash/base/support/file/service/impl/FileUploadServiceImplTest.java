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
package top.ruilink.inkwash.base.support.file.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.support.file.api.view.FileView;
import top.ruilink.inkwash.base.support.file.domain.MediaFile;
import top.ruilink.inkwash.base.support.file.mapper.FileMapper;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;

/**
 * Upload validation must reject a file whose name carries no extension.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class FileUploadServiceImplTest {

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private FileMapper fileMapper;

    @InjectMocks
    private FileUploadServiceImpl fileUploadService;

    private static final byte[] PNG_HEADER = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };

    @Test
    @DisplayName("没有扩展名的文件直接拒绝，不落盘也不入库")
    void upload_NoExtension_Rejected() {
        MockMultipartFile file = new MockMultipartFile("file", "README", "application/octet-stream",
            PNG_HEADER);

        BusinessException ex = assertThrows(BusinessException.class, () -> fileUploadService.upload(file, 1));

        assertEquals("error.file.type_not_allowed", ex.getMessageKey());
        verify(fileStorageService, never()).upload(any(), anyString(), anyString());
        verify(fileMapper, never()).insert(any());
    }

    @Test
    @DisplayName("以点结尾的文件名同样没有扩展名，也要拒绝")
    void upload_TrailingDot_Rejected() {
        MockMultipartFile file = new MockMultipartFile("file", "archive.", "application/octet-stream",
            PNG_HEADER);

        BusinessException ex = assertThrows(BusinessException.class, () -> fileUploadService.upload(file, 1));

        assertEquals("error.file.type_not_allowed", ex.getMessageKey());
        verify(fileStorageService, never()).upload(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("扩展名只解析一次：已校验的小写扩展名原样交给存储层")
    void upload_PassesValidatedExtensionToStorage() {
        MockMultipartFile file = new MockMultipartFile("file", "Photo.PNG", "image/png",
            PNG_HEADER);
        when(fileStorageService.upload(file, "public", "png"))
            .thenReturn(new FileStorageService.UploadResult("2026-11/public/uuid.png", 1, "image/png"));

        FileView view = fileUploadService.upload(file, 1);

        assertEquals("Photo.PNG", view.getOriginalName());
        verify(fileStorageService).upload(file, "public", "png");
    }

    @Test
    @DisplayName("伪装为 PNG 的 HTML 内容在落盘前被拒绝")
    void upload_HtmlDisguisedAsPng_RejectedByHeader() {
        MockMultipartFile file = new MockMultipartFile("file", "evil.png", "image/png",
            "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        BusinessException ex = assertThrows(BusinessException.class, () -> fileUploadService.upload(file, 1));

        assertEquals("error.file.type_mismatch", ex.getMessageKey());
        verify(fileStorageService, never()).upload(any(), anyString(), anyString());
        verify(fileMapper, never()).insert(any());
    }

    @Test
    @DisplayName("入库失败时删除已落盘的文件，事务回滚不留孤儿")
    void upload_InsertFails_DeletesStoredFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png",
            PNG_HEADER);
        when(fileStorageService.upload(file, "public", "png"))
            .thenReturn(new FileStorageService.UploadResult("2026-11/public/uuid.png", 1, "image/png"));
        doThrow(new IllegalStateException("db down")).when(fileMapper).insert(any());

        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThrows(IllegalStateException.class, () -> fileUploadService.upload(file, 1));
            completeSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(fileStorageService).delete("2026-11/public/uuid.png");
    }

    @Test
    @DisplayName("提交成功后保留文件")
    void upload_CommitSucceeds_KeepsStoredFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png",
            PNG_HEADER);
        when(fileStorageService.upload(file, "public", "png"))
            .thenReturn(new FileStorageService.UploadResult("2026-11/public/uuid.png", 1, "image/png"));

        TransactionSynchronizationManager.initSynchronization();
        try {
            fileUploadService.upload(file, 1);
            completeSynchronizations(TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(fileStorageService, never()).delete(anyString());
    }

    @Test
    @DisplayName("删除文件：先删库记录，提交成功后才删物理文件")
    void delete_DefersPhysicalDeletionUntilCommit() {
        MediaFile entity = new MediaFile();
        entity.setId(5L);
        entity.setFileKey("2026-11/public/gone.png");
        when(fileMapper.selectById(5L)).thenReturn(entity);

        TransactionSynchronizationManager.initSynchronization();
        try {
            fileUploadService.delete(5L);
            verify(fileStorageService, never()).delete(anyString());
            completeCommits();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(fileMapper).deleteById(5L);
        verify(fileStorageService).delete("2026-11/public/gone.png");
    }

    @Test
    @DisplayName("删除文件：事务回滚时保留物理文件，避免出现指向空文件的记录")
    void delete_RollbackKeepsStoredFile() {
        MediaFile entity = new MediaFile();
        entity.setId(5L);
        entity.setFileKey("2026-11/public/kept.png");
        when(fileMapper.selectById(5L)).thenReturn(entity);

        TransactionSynchronizationManager.initSynchronization();
        try {
            fileUploadService.delete(5L);
            completeSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(fileStorageService, never()).delete(anyString());
    }

    @Test
    @DisplayName("删除文件：数据库删除失败时不删物理文件")
    void delete_DbFailureKeepsStoredFile() {
        MediaFile entity = new MediaFile();
        entity.setId(5L);
        entity.setFileKey("2026-11/public/kept-too.png");
        when(fileMapper.selectById(5L)).thenReturn(entity);
        doThrow(new IllegalStateException("db down")).when(fileMapper).deleteById(5L);

        assertThrows(IllegalStateException.class, () -> fileUploadService.delete(5L));

        verify(fileStorageService, never()).delete(anyString());
    }

    @Test
    @DisplayName("按 fileKey 删除同样推迟到提交之后")
    void deleteByKey_DefersPhysicalDeletionUntilCommit() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            fileUploadService.deleteByKey("2026-11/public/keyed.png");
            verify(fileStorageService, never()).delete(anyString());
            completeCommits();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(fileMapper).deleteByFileKey("2026-11/public/keyed.png");
        verify(fileStorageService).delete("2026-11/public/keyed.png");
    }

    private static void completeSynchronizations(int status) {
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(synchronization -> synchronization.afterCompletion(status));
    }

    private static void completeCommits() {
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(TransactionSynchronization::afterCommit);
    }
}
