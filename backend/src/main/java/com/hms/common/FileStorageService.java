package com.hms.common;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.*;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg", "webp", "txt");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/png",
            "image/jpeg",
            "image/webp",
            "text/plain"
    );

    private final HmsProperties properties;
    private Path rootDir;

    @PostConstruct
    void init() {
        rootDir = Paths.get(properties.storage().uploadDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(rootDir);
            log.info("Local file storage initialized at {}", rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not initialize upload directory: " + rootDir, e);
        }
    }

    public StoredFile store(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please select a non-empty file to upload.");
        }
        if (file.getSize() > properties.storage().maxFileSizeBytes()) {
            throw ApiException.badRequest("File size exceeds maximum allowed size (10MB).");
        }
        String original = file.getOriginalFilename() == null ? "document" : Paths.get(file.getOriginalFilename()).getFileName().toString();
        String ext = extractExtension(original);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Unsupported file type. Allowed: PDF, PNG, JPG, JPEG, WEBP, TXT.");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(contentType) && !"application/octet-stream".equals(contentType)) {
            throw ApiException.badRequest("Unsupported MIME type: " + contentType);
        }

        String safeFolder = subFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        Path targetDir = rootDir.resolve(safeFolder).normalize();
        if (!targetDir.startsWith(rootDir)) {
            throw ApiException.badRequest("Invalid storage directory.");
        }

        String storedName = UUID.randomUUID() + "." + ext;
        Path targetFile = targetDir.resolve(storedName).normalize();
        if (!targetFile.startsWith(rootDir)) {
            throw ApiException.badRequest("Invalid file path.");
        }

        try {
            Files.createDirectories(targetDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Failed to store file", e);
            throw new RuntimeException("Failed to store uploaded file.", e);
        }

        String relativeKey = safeFolder + "/" + storedName;
        String resolvedContentType = "application/octet-stream".equals(contentType) ? guessContentType(ext) : contentType;
        return new StoredFile(relativeKey, original, resolvedContentType, file.getSize());
    }

    public Resource loadAsResource(String storageKey) {
        try {
            Path file = rootDir.resolve(storageKey).normalize();
            if (!file.startsWith(rootDir) || !Files.exists(file) || !Files.isReadable(file)) {
                throw ApiException.notFound("Requested file was not found.");
            }
            return new UrlResource(file.toUri());
        } catch (MalformedURLException e) {
            throw ApiException.notFound("Requested file was not found.");
        }
    }

    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) return;
        try {
            Path file = rootDir.resolve(storageKey).normalize();
            if (file.startsWith(rootDir)) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            log.warn("Could not delete file {}: {}", storageKey, e.getMessage());
        }
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) return "";
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private String guessContentType(String ext) {
        return switch (ext) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "text/plain";
        };
    }

    public record StoredFile(String storageKey, String originalFilename, String contentType, long sizeBytes) {}
}
