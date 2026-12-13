package com.virtualclassroom.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path uploadRoot;

    public FileStorageService(@Value("${app.upload.dir:./uploads}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload directory: " + this.uploadRoot, ex);
        }
    }

    public StoredFile store(MultipartFile file, String subFolder) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file cannot be empty.");
        }
        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "file"
        );
        if (originalName.contains("..")) {
            throw new IllegalArgumentException("Invalid file name: " + originalName);
        }

        String safeFolder = subFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        Path targetDir = this.uploadRoot.resolve(safeFolder).normalize();
        String uniqueName = UUID.randomUUID() + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");

        try {
            Files.createDirectories(targetDir);
            Path targetPath = targetDir.resolve(uniqueName).normalize();
            if (!targetPath.startsWith(this.uploadRoot)) {
                throw new IllegalArgumentException("Invalid storage path.");
            }
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            String relativePath = safeFolder + "/" + uniqueName;
            return new StoredFile(originalName, relativePath, file.getContentType(), file.getSize());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file: " + originalName, ex);
        }
    }

    public StoredFile storeBytes(byte[] bytes, String subFolder, String fileName, String contentType) {
        String safeFolder = subFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        Path targetDir = this.uploadRoot.resolve(safeFolder).normalize();
        String uniqueName = UUID.randomUUID() + "_" + fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        try {
            Files.createDirectories(targetDir);
            Path targetPath = targetDir.resolve(uniqueName).normalize();
            Files.write(targetPath, bytes);
            String relativePath = safeFolder + "/" + uniqueName;
            return new StoredFile(fileName, relativePath, contentType, bytes.length);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write file: " + fileName, ex);
        }
    }

    public Resource loadAsResource(String relativePath) {
        try {
            Path filePath = this.uploadRoot.resolve(relativePath).normalize();
            if (!filePath.startsWith(this.uploadRoot)) {
                throw new IllegalArgumentException("Invalid file path access.");
            }
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new IllegalStateException("File not found: " + relativePath);
        } catch (MalformedURLException ex) {
            throw new IllegalStateException("Malformed file path: " + relativePath, ex);
        }
    }

    public void deleteIfExists(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return;
        }
        try {
            Path filePath = this.uploadRoot.resolve(relativePath).normalize();
            if (filePath.startsWith(this.uploadRoot)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException ignored) {
        }
    }

    public record StoredFile(String originalName, String relativePath, String contentType, long size) {}
}
