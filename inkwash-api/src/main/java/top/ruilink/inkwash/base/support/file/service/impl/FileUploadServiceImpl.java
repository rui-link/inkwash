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

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.provider.CurrentUserProvider;
import top.ruilink.inkwash.base.support.file.api.query.FileQuery;
import top.ruilink.inkwash.base.support.file.api.view.FileView;
import top.ruilink.inkwash.base.support.file.domain.MediaFile;
import top.ruilink.inkwash.base.support.file.enums.FileFolderType;
import top.ruilink.inkwash.base.support.file.mapper.FileMapper;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;
import top.ruilink.inkwash.base.support.file.service.FileUploadService;
import top.ruilink.inkwash.base.support.file.util.MimeTypeValidator;
import top.ruilink.inkwash.base.util.PageUtil;

/**
 * File upload, query and deletion service implementation.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class FileUploadServiceImpl implements FileUploadService {

    private final FileStorageService fileStorageService;
    private final FileMapper fileMapper;

    public FileUploadServiceImpl(FileStorageService fileStorageService, FileMapper fileMapper) {
        this.fileStorageService = fileStorageService;
        this.fileMapper = fileMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public FileView upload(MultipartFile file, Integer folderType) {
        FileFolderType folder = (folderType != null) ? FileFolderType.fromCode(folderType) : FileFolderType.PUBLIC;

        String originalName = file.getOriginalFilename();
        String ext = extractExtension(originalName);
        // 拒绝无扩展名的文件
        if (ext.isEmpty() || !folder.isExtensionAllowed(ext)) {
            throw new BusinessException("error.file.type_not_allowed");
        }
        if (file.getSize() > folder.getMaxFileSize()) {
            throw new BusinessException("error.file.size_exceeded");
        }
        MimeTypeValidator.validate(ext, file.getContentType());
        MimeTypeValidator.validateContent(ext, readHead(file));

        String path = folder.getFolderName();
        FileStorageService.UploadResult uploadResult = fileStorageService.upload(file, path, ext);
        String fileKey = uploadResult.fileKey();
        // 先落盘、后入库：入库/提交失败时必须把文件删掉。
        boolean rollbackCleanupRegistered = registerRollbackCleanup(fileKey);

        MediaFile entity = new MediaFile();
        entity.setFolderType(folder.getCode());
        entity.setOriginalName(originalName);
        entity.setFileKey(fileKey);
        entity.setFileSize(uploadResult.size());
        entity.setMimeType(uploadResult.mimeType());
        Long userId = null;
        if (CurrentUserProvider.isAuthenticated()) {
            try {
                userId = CurrentUserProvider.getCurrentUserIdOrNull();
            } catch (Exception e) {
                log.debug("无法获取用户ID", e);
            }
        }
        entity.setCreator(userId);
        entity.setCreateTime(LocalDateTime.now());
        try {
            fileMapper.insert(entity);
        } catch (RuntimeException e) {
            // 事务同步未生效时的兜底（例如直接调用）；已登记回调时由回调统一删除，
            // 避免删两次。
            if (!rollbackCleanupRegistered) {
                deleteStoredFile(fileKey);
            }
            throw e;
        }

        return toView(entity);
    }

    /**
     * Registers cleanup for a transaction that does not commit. Mirrors
     * {@code ArticleServiceImpl.deleteCoverAfterCommit}: the callback never runs on
     * a successful commit, so a failed insert or commit leaves no file behind while
     * a successful upload keeps it.
     *
     * @return {@code true} when a callback was registered, meaning the caller must
     *         not delete the file itself
     */
    private boolean registerRollbackCleanup(String fileKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return false;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    deleteStoredFile(fileKey);
                }
            }
        });
        return true;
    }

    private void deleteStoredFile(String fileKey) {
        try {
            fileStorageService.delete(fileKey);
        } catch (Exception e) {
            log.error("删除未入库的上传文件失败，需补偿任务清理, fileKey={}", fileKey, e);
        }
    }

    public FileView getById(Long id) {
        MediaFile entity = fileMapper.selectById(id);
        if (entity == null)
            throw new BusinessException("error.file.not_found");
        return toView(entity);
    }

    public String getUrl(String fileKey) {
        return fileStorageService.getFileUrl(fileKey);
    }

    public List<FileView> getFileList(List<String> fileKeys) {
        if (fileKeys == null || fileKeys.isEmpty())
            return Collections.emptyList();
        List<MediaFile> entities = fileMapper.selectByKeys(fileKeys);
        return entities.stream().map(this::toView).collect(Collectors.toList());
    }

    public PageResult<FileView> queryPage(FileQuery param) {
        int offset = (int) PageUtil.offset(param.getPage(), param.getSize());
        List<MediaFile> list = fileMapper.selectPage(offset, param.getSize());
        long total = fileMapper.count();
        List<FileView> views = list.stream().map(this::toView).collect(Collectors.toList());
        Page<FileView> page = PageUtil.toPage(views, param.getPage(), param.getSize(), total);
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        MediaFile entity = fileMapper.selectById(id);
        if (entity == null)
            return;
        fileMapper.deleteById(id);
        // Physical storage cannot be rolled back. Delete only after the row
        // deletion commits; otherwise a failed insert/update leaves a row that
        // points at a missing file.
        deleteStoredFileAfterCommit(entity.getFileKey());
        log.info("文件已删除, id={}, fileKey={}", id, entity.getFileKey());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByKey(String fileKey) {
        if (fileKey == null || fileKey.isEmpty())
            return;
        fileMapper.deleteByFileKey(fileKey);
        deleteStoredFileAfterCommit(fileKey);
        log.info("按fileKey删除文件, fileKey={}", fileKey);
    }

    /**
     * Removes the physical file once the surrounding transaction commits. When
     * there is no active synchronization (direct, non-transactional calls) the
     * DB row is already gone, so delete immediately.
     */
    private void deleteStoredFileAfterCommit(String fileKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            deleteStoredFile(fileKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteStoredFile(fileKey);
            }
        });
    }

    /**
     * Reads at most the first 16 bytes so magic-byte checks never buffer the
     * entire upload.
     */
    private static byte[] readHead(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(16);
        } catch (IOException e) {
            throw new BusinessException("error.file.upload_failed");
        }
    }

    /**
     * Returns the lowercase extension without a leading dot, or an empty string
     * when the name carries none — a missing name, a dotfile such as {@code .env},
     * or a trailing dot. The single source of truth for the extension, shared with
     * {@link FileStorageService}.
     */
    private static String extractExtension(String originalName) {
        if (originalName == null) {
            return "";
        }
        int dot = originalName.lastIndexOf('.');
        if (dot <= 0 || dot == originalName.length() - 1) {
            return "";
        }
        return originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private FileView toView(MediaFile entity) {
        FileView view = new FileView();
        view.setId(entity.getId());
        view.setFolderType(entity.getFolderType());
        view.setOriginalName(entity.getOriginalName());
        view.setFileKey(entity.getFileKey());
        view.setFileSize(entity.getFileSize());
        view.setMimeType(entity.getMimeType());
        view.setUrl(fileStorageService.getFileUrl(entity.getFileKey()));
        view.setCreateTime(entity.getCreateTime());
        return view;
    }
}
