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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.support.file.config.FileStorageProperties;
import top.ruilink.inkwash.base.support.file.service.FileStorageService;

/**
 * Local filesystem file storage service implementation.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@ConditionalOnProperty(name = "file.storage.mode", havingValue = "local", matchIfMissing = true)
@Service
public class LocalStorageServiceImpl implements FileStorageService {

    private final FileStorageProperties properties;

    private String uploadPath;

    private Path uploadBase;

    private String urlPrefix;

    public LocalStorageServiceImpl(FileStorageProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        this.uploadPath = properties.getLocal().getUploadPath();
        this.urlPrefix = properties.getLocal().getUrlPrefix();
        if (urlPrefix == null || urlPrefix.isEmpty()) {
            urlPrefix = "/uploads/";
        }
        this.uploadBase = Paths.get(uploadPath).toAbsolutePath().normalize();
        Path dir = Paths.get(uploadPath);
        if (!Files.exists(dir)) {
            try {
                Files.createDirectories(dir);
                log.info("文件上传目录已创建: {}", dir.toAbsolutePath());
            } catch (IOException e) {
                log.error("创建文件上传目录失败: {}", e.getMessage());
            }
        }
    }

    @Override
    public UploadResult upload(MultipartFile file, String path, String extension) {
        // 扩展名由调用方解析并校验后传进来：存储层不再从原始文件名独立解析一次
        String suffix = (extension == null || extension.isEmpty()) ? "" : "." + extension;
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String fileKey = datePath + "/" + (path != null ? path + "/" : "") + uuid + suffix;

        Path targetPath = resolveWithinBase(fileKey);
        try {
            Files.createDirectories(targetPath.getParent());
            try (InputStream is = file.getInputStream()) {
                Files.copy(is, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return new UploadResult(fileKey, file.getSize(), file.getContentType());
        } catch (IOException e) {
            throw new BusinessException("error.file.upload_failed");
        }
    }

    @Override
    public String getFileUrl(String fileKey) {
        if (fileKey == null || fileKey.isEmpty())
            return null;
        return urlPrefix + fileKey;
    }

    @Override
    public byte[] download(String fileKey) {
        Path filePath = resolveWithinBase(fileKey);
        try {
            return Files.readAllBytes(filePath);
        } catch (IOException e) {
            throw new BusinessException("error.file.download_failed");
        }
    }

    @Override
    public InputStream downloadStream(String fileKey) throws IOException {
        Path filePath = resolveWithinBase(fileKey);
        if (!Files.exists(filePath)) {
            throw new BusinessException("error.file.not_found");
        }
        return Files.newInputStream(filePath);
    }

    @Override
    public void delete(String fileKey) {
        try {
            Path filePath = resolveWithinBase(fileKey);
            Files.deleteIfExists(filePath);
            // Remove now empty parent directories (yyyy-MM/folderName)
            Path parent = filePath.getParent();
            while (parent != null && parent.startsWith(uploadBase) && !parent.equals(uploadBase)) {
                if (Files.isDirectory(parent) && isDirectoryEmpty(parent)) {
                    Files.delete(parent);
                    log.debug("已清理空目录: {}", parent);
                } else {
                    break;
                }
                parent = parent.getParent();
            }
        } catch (IOException e) {
            log.warn("删除文件失败: {}", e.getMessage());
        }
    }

    /**
     * Resolves a stored key against the upload root and rejects any key that
     * escapes it.
     */
    private Path resolveWithinBase(String fileKey) {
        Path base = uploadBase != null ? uploadBase : Paths.get(uploadPath).toAbsolutePath().normalize();
        Path resolved = base.resolve(fileKey).normalize();
        if (!resolved.startsWith(base)) {
            log.warn("拒绝越界文件键: {}", fileKey);
            throw new BusinessException("error.file.path_invalid");
        }
        return resolved;
    }

    private boolean isDirectoryEmpty(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.findFirst().isEmpty();
        }
    }
}
