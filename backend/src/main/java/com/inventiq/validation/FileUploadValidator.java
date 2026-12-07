package com.inventiq.validation;

import com.inventiq.exception.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class FileUploadValidator {

    private static final long MAX_SPREADSHEET_SIZE = 10L * 1024 * 1024; // 10 MB
    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024; // 5 MB

    private static final Set<String> ALLOWED_SPREADSHEET_EXTENSIONS = Set.of("csv", "xlsx", "xls");
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "webp");
    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of(
            "image/png", "image/jpeg", "image/jpg", "image/webp"
    );

    public String validateSpreadsheet(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please select a non-empty CSV or Excel file");
        }
        if (file.getSize() > MAX_SPREADSHEET_SIZE) {
            throw new BadRequestException("Spreadsheet file exceeds maximum size of 10MB");
        }
        String ext = extractExtension(file.getOriginalFilename());
        if (!ALLOWED_SPREADSHEET_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported file format. Allowed formats: .csv, .xlsx, .xls");
        }
        return ext;
    }

    public String validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please select a non-empty image file");
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new BadRequestException("Image file exceeds maximum size of 5MB");
        }
        String ext = extractExtension(file.getOriginalFilename());
        if (!ALLOWED_IMAGE_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported image format. Allowed formats: PNG, JPG, JPEG, WEBP");
        }
        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_IMAGE_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BadRequestException("Invalid image MIME type: " + contentType);
        }
        validateImageSignature(file, ext);
        return ext;
    }

    private void validateImageSignature(MultipartFile file, String extension) {
        try (InputStream input = file.getInputStream()) {
            byte[] header = input.readNBytes(12);
            boolean valid = switch (extension) {
                case "png" -> header.length >= 8
                        && header[0] == (byte) 0x89
                        && header[1] == 0x50
                        && header[2] == 0x4e
                        && header[3] == 0x47
                        && header[4] == 0x0d
                        && header[5] == 0x0a
                        && header[6] == 0x1a
                        && header[7] == 0x0a;
                case "jpg", "jpeg" -> header.length >= 3
                        && header[0] == (byte) 0xff
                        && header[1] == (byte) 0xd8
                        && header[2] == (byte) 0xff;
                case "webp" -> header.length >= 12
                        && header[0] == 'R'
                        && header[1] == 'I'
                        && header[2] == 'F'
                        && header[3] == 'F'
                        && header[8] == 'W'
                        && header[9] == 'E'
                        && header[10] == 'B'
                        && header[11] == 'P';
                default -> false;
            };
            if (!valid) {
                throw new BadRequestException("Image contents do not match the file extension");
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded image", e);
        }
    }

    private String extractExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1).trim().toLowerCase();
    }
}
