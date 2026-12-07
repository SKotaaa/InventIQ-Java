package com.inventiq.controller;

import com.inventiq.service.FileStorageService;
import com.inventiq.security.SecurityUtils;
import org.springframework.http.CacheControl;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file) {
        String url = fileStorageService.storeProductImage(SecurityUtils.getCurrentUserId(), file);
        return ResponseEntity.ok(Map.of("url", url));
    }

    @GetMapping("/{filename}")
    public ResponseEntity<Resource> serveLegacyFile(@PathVariable String filename) {
        Resource resource = fileStorageService.loadLegacyProductImage(SecurityUtils.getCurrentUserId(), filename);
        return imageResponse(filename, resource);
    }

    @GetMapping("/{ownerId}/{filename}")
    public ResponseEntity<Resource> serveFile(
            @PathVariable String ownerId,
            @PathVariable String filename) {
        Resource resource = fileStorageService.loadProductImage(SecurityUtils.getCurrentUserId(), ownerId, filename);
        return imageResponse(filename, resource);
    }

    private ResponseEntity<Resource> imageResponse(String filename, Resource resource) {
        MediaType mediaType = filename.toLowerCase().endsWith(".png")
                ? MediaType.IMAGE_PNG
                : (filename.toLowerCase().endsWith(".webp") ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG);
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noCache().cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }
}
