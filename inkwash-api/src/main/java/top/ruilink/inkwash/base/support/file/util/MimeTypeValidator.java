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
package top.ruilink.inkwash.base.support.file.util;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import top.ruilink.inkwash.base.exception.BusinessException;

/**
 * Upload file extension, declared MIME type, and file header (magic bytes)
 * validation helper.
 *
 * The MIME type is taken from the client-supplied {@code Content-Type} header
 * and is therefore not trustworthy on its own; {@link #validateContent} checks
 * the leading file bytes against the extension so HTML/script payloads cannot be
 * disguised as images or documents. Extensions without a known binary signature
 * (such as {@code txt}) and unknown extensions are accepted without byte checks.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class MimeTypeValidator {

    private MimeTypeValidator() {
    }

    private static final Map<String, Set<String>> EXTENSION_TO_MIME = Map.ofEntries(
        Map.entry("jpg", Set.of("image/jpeg")), Map.entry("jpeg", Set.of("image/jpeg")),
        Map.entry("png", Set.of("image/png")), Map.entry("gif", Set.of("image/gif")),
        Map.entry("bmp", Set.of("image/bmp", "image/x-ms-bmp")), Map.entry("webp", Set.of("image/webp")),
        Map.entry("pdf", Set.of("application/pdf")), Map.entry("doc", Set.of("application/msword")),
        Map.entry("docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
        Map.entry("xls", Set.of("application/vnd.ms-excel")),
        Map.entry("xlsx", Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")),
        Map.entry("txt", Set.of("text/plain")), Map.entry("zip", Set.of("application/zip")),
        Map.entry("rar", Set.of("application/vnd.rar", "application/x-rar-compressed")),
        Map.entry("mp3", Set.of("audio/mpeg", "audio/mp3")),
        Map.entry("wav", Set.of("audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave")),
        Map.entry("aac", Set.of("audio/aac")), Map.entry("ogg", Set.of("audio/ogg", "application/ogg")),
        Map.entry("flac", Set.of("audio/flac", "audio/x-flac")),
        Map.entry("mp4", Set.of("video/mp4", "application/mp4")),
        Map.entry("avi", Set.of("video/x-msvideo", "video/avi")), Map.entry("mov", Set.of("video/quicktime")),
        Map.entry("mkv", Set.of("video/x-matroska", "video/matroska")), Map.entry("webm", Set.of("video/webm")));

    /**
     * Reject an upload whose declared MIME type does not match its extension.
     *
     * @param extension        file extension, with or without a leading dot
     * @param declaredMimeType MIME type declared by the client, may carry
     *                         parameters such as {@code ; charset=UTF-8}
     * @throws BusinessException if the declared type contradicts the extension
     */
    public static void validate(String extension, String declaredMimeType) {
        if (extension == null || extension.isEmpty())
            return;
        String ext = extension.toLowerCase().replaceFirst("^\\.", "");

        Set<String> expected = EXTENSION_TO_MIME.get(ext);
        if (expected == null)
            return;
        if (declaredMimeType == null || declaredMimeType.isBlank())
            return;

        String actual = declaredMimeType.trim().toLowerCase();
        int parameterStart = actual.indexOf(';');
        if (parameterStart >= 0) {
            actual = actual.substring(0, parameterStart).trim();
        }

        if (expected.contains(actual))
            return;
        throw new BusinessException("error.file.type_mismatch");
    }

    /**
     * Rejects a binary upload whose leading bytes do not match its extension.
     *
     * @param extension file extension, with or without a leading dot
     * @param head      up to the first 16 bytes of the uploaded content
     * @throws BusinessException if the header contradicts the extension, or if a
     *                           signature-bearing extension has no content
     */
    public static void validateContent(String extension, byte[] head) {
        if (extension == null || extension.isEmpty()) {
            return;
        }
        String ext = extension.toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
        boolean matches = switch (ext) {
            case "jpg", "jpeg" -> startsWith(head, new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF });
            case "png" -> startsWith(head,
                new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A });
            case "gif" -> startsWith(head, ascii("GIF8"));
            case "bmp" -> startsWith(head, ascii("BM"));
            case "webp" -> startsWith(head, ascii("RIFF")) && matchesAt(head, 8, ascii("WEBP"));
            case "pdf" -> startsWith(head, ascii("%PDF-"));
            case "zip", "docx", "xlsx" -> startsWith(head, new byte[] { 0x50, 0x4B, 0x03, 0x04 })
                || startsWith(head, new byte[] { 0x50, 0x4B, 0x05, 0x06 });
            case "rar" -> startsWith(head, ascii("Rar!"));
            case "doc", "xls" -> startsWith(head, new byte[] { (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0 });
            case "mp3" -> startsWith(head, ascii("ID3")) || startsWith(head, new byte[] { (byte) 0xFF, (byte) 0xFB });
            case "wav" -> startsWith(head, ascii("RIFF")) && matchesAt(head, 8, ascii("WAVE"));
            case "aac" -> startsWith(head, new byte[] { (byte) 0xFF, (byte) 0xF1 })
                || startsWith(head, new byte[] { (byte) 0xFF, (byte) 0xF9 });
            case "ogg" -> startsWith(head, ascii("OggS"));
            case "flac" -> startsWith(head, ascii("fLaC"));
            case "mp4", "mov" -> matchesAt(head, 4, ascii("ftyp"));
            case "avi" -> startsWith(head, ascii("RIFF")) && matchesAt(head, 8, ascii("AVI "));
            case "mkv", "webm" -> startsWith(head, new byte[] { 0x1A, 0x45, (byte) 0xDF, (byte) 0xA3 });
            default -> true;
        };
        if (!matches) {
            throw new BusinessException("error.file.type_mismatch");
        }
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static boolean startsWith(byte[] head, byte[] signature) {
        return matchesAt(head, 0, signature);
    }

    private static boolean matchesAt(byte[] head, int offset, byte[] signature) {
        if (head == null || head.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (head[offset + i] != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
