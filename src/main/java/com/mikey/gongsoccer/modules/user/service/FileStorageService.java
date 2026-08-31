package com.mikey.gongsoccer.modules.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileStorageService {
    @Value("${file.upload-dir:uploads/avatars}")
    private String uploadDir;

    public String store(MultipartFile file, Long userId) {
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new RuntimeException("Avatar must be an image file");
        }

        try {
            Path dir = Paths.get(uploadDir).toAbsolutePath();
            Files.createDirectories(dir);

            String originalFilename = Path.of(file.getOriginalFilename()).getFileName().toString();
            String filename = userId + "-" + UUID.randomUUID() + "-" + originalFilename;
            Path target = dir.resolve(filename);
            Files.copy(file.getInputStream(), target);

            return "/uploads/avatars/" + filename;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to store avatar", e);
        }
    }
}
