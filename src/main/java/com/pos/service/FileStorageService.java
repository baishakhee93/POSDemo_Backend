package com.pos.service;

import com.pos.entity.StoredFile;
import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.repository.StoredFileRepository;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;

@Service
public class FileStorageService {

    private final StoredFileRepository fileRepository;

    public FileStorageService(StoredFileRepository fileRepository) {
        this.fileRepository = fileRepository;
    }

    /**
     * Saves an uploaded image file as a public StoredFile and returns its complete download URL.
     */
    public String storeImage(MultipartFile file, MultipartFile fallbackImage, UserAccount owner) throws IOException {
        MultipartFile target = (file != null && !file.isEmpty()) ? file : fallbackImage;
        if (target == null || target.isEmpty()) {
            throw new BadRequestException("Image file is required");
        }
        StoredFile storedFile = new StoredFile();
        storedFile.setFileName(target.getOriginalFilename() != null ? target.getOriginalFilename() : "image.png");
        storedFile.setContentType(target.getContentType() != null ? target.getContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        storedFile.setSizeBytes(target.getSize());
        storedFile.setData(target.getBytes());
        storedFile.setOwnerUserId(owner != null ? owner.getId() : null);
        storedFile.setPrivateFile(false);
        StoredFile saved = fileRepository.save(storedFile);
        return buildPublicFileUrl(saved.getId());
    }

    public static String buildPublicFileUrl(Long fileId) {
        return toAbsoluteSingleUrl("/api/v1/files/" + fileId);
    }

    /**
     * Converts any stored relative /api/v1/files/... or /api/v1/uploads/... URL (or comma-separated list)
     * into a complete URL based on the active HTTP request when available.
     */
    public static String toAbsoluteUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String[] parts = rawUrl.split(",");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(toAbsoluteSingleUrl(trimmed));
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    public static String firstImageUrl(String rawImages) {
        String resolved = toAbsoluteUrl(rawImages);
        if (resolved == null || resolved.isBlank()) {
            return null;
        }
        int comma = resolved.indexOf(',');
        return (comma >= 0 ? resolved.substring(0, comma) : resolved).trim();
    }

    private static String toAbsoluteSingleUrl(String item) {
        if (item == null || item.isBlank()) {
            return null;
        }
        String trimmed = item.trim();
        if (trimmed.startsWith("/api/v1/files/") || trimmed.startsWith("/api/v1/uploads/")) {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes) {
                return ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path(trimmed)
                        .toUriString();
            }
        }
        return trimmed;
    }

    /**
     * Normalizes an image URL string, returning null when blank.
     */
    public String normalizeImageUrl(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }
}
