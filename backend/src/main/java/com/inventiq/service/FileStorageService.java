package com.inventiq.service;

import com.inventiq.exception.BadRequestException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.repository.ProductRepository;
import com.inventiq.validation.FileUploadValidator;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileStorageService {

    private final Path uploadRoot;
    private final FileUploadValidator fileUploadValidator;
    private final ProductRepository productRepository;

    public FileStorageService(
            @Value("${app.storage.upload-dir:uploads}") String uploadDir,
            FileUploadValidator fileUploadValidator,
            ProductRepository productRepository) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.fileUploadValidator = fileUploadValidator;
        this.productRepository = productRepository;
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(uploadRoot);
    }

    public String storeProductImage(String userId, MultipartFile file) {
        String ext = fileUploadValidator.validateImage(file);
        String filename = UUID.randomUUID() + "." + ext;
        Path userRoot = uploadRoot.resolve(userId).normalize();
        Path target = userRoot.resolve(filename).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new BadRequestException("Invalid file path");
        }
        try {
            Files.createDirectories(userRoot);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target);
            }
            return "/api/files/" + userId + "/" + filename;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store uploaded image", e);
        }
    }

    public Resource loadProductImage(String requestingUserId, String ownerId, String filename) {
        if (!requestingUserId.equals(ownerId)) {
            throw new ResourceNotFoundException("File not found");
        }
        return loadFromDirectory(uploadRoot.resolve(ownerId), filename);
    }

    public Resource loadLegacyProductImage(String requestingUserId, String filename) {
        validateFilename(filename);
        String legacyUrl = "/api/files/" + filename;
        if (!productRepository.existsByUser_IdAndImage(requestingUserId, legacyUrl)) {
            throw new ResourceNotFoundException("File not found");
        }
        return loadFromDirectory(uploadRoot, filename);
    }

    private Resource loadFromDirectory(Path directory, String filename) {
        validateFilename(filename);
        Path normalizedDirectory = directory.toAbsolutePath().normalize();
        Path filePath = normalizedDirectory.resolve(filename).normalize();
        if (!filePath.startsWith(normalizedDirectory)) {
            throw new BadRequestException("Invalid filename");
        }
        try {
            if (!Files.isRegularFile(filePath)) {
                throw new ResourceNotFoundException("File not found");
            }
            return new UrlResource(filePath.toUri());
        } catch (IOException e) {
            throw new ResourceNotFoundException("File not found");
        }
    }

    private void validateFilename(String filename) {
        if (filename == null || !filename.matches("(?i)[a-f0-9-]{36}\\.(png|jpe?g|webp)")) {
            throw new BadRequestException("Invalid filename");
        }
    }
}
