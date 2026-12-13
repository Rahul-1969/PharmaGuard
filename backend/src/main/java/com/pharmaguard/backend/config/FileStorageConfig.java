package com.pharmaguard.backend.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Configuration for local filesystem photo storage.
 * The upload directory is read from the REPORT_UPLOAD_DIR environment variable
 * (via report.upload-dir in application.yml), consistent with the project's
 * .env-based configuration convention.
 *
 * The directory is created on startup if it does not already exist.
 */
@Configuration
public class FileStorageConfig {

    @Value("${report.upload-dir:./uploads/reports}")
    private String uploadDirValue;

    private Path uploadDir;

    @PostConstruct
    public void init() throws IOException {
        this.uploadDir = Paths.get(uploadDirValue).toAbsolutePath().normalize();
        Files.createDirectories(this.uploadDir);
    }

    public Path getUploadDir() {
        return uploadDir;
    }
}
