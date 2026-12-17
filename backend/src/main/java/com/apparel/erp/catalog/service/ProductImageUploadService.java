package com.apparel.erp.catalog.service;

import com.apparel.erp.catalog.dto.UploadImageResponse;
import com.apparel.erp.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

@Service
public class ProductImageUploadService {

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    public static final String PRODUCT_IMAGE_URL_PREFIX = "/uploads/products/";

    private final Path uploadRootDir;

    public ProductImageUploadService(@Value("${app.upload.dir:./uploads}") String uploadDir) {
        this.uploadRootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public UploadImageResponse uploadProductImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "請選擇要上傳的商品圖片檔案");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "FILE_TOO_LARGE",
                    "商品圖片檔案大小不可超過 5MB");
        }

        ImageFormat extensionFormat = detectFormatByExtension(file.getOriginalFilename());
        ImageFormat magicFormat = detectFormatByMagicBytes(file);
        if (extensionFormat == null || magicFormat == null || extensionFormat != magicFormat) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_FORMAT",
                    "僅支援 JPEG (.jpg/.jpeg)、PNG (.png) 與 WebP (.webp) 圖片格式");
        }

        String storedFilename = UUID.randomUUID() + "." + magicFormat.canonicalExtension;
        Path productsDir = uploadRootDir.resolve("products").normalize();
        if (!productsDir.startsWith(uploadRootDir)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_UPLOAD_PATH", "非法的上傳目錄設定");
        }

        Path targetPath = productsDir.resolve(storedFilename).normalize();
        if (!targetPath.startsWith(productsDir)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_UPLOAD_PATH", "非法的檔案儲存路徑");
        }

        try {
            Files.createDirectories(productsDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_STORAGE_FAILED",
                    "商品圖片儲存失敗，請稍後再試");
        }

        return new UploadImageResponse(PRODUCT_IMAGE_URL_PREFIX + storedFilename);
    }

    private ImageFormat detectFormatByExtension(String originalFilename) {
        if (originalFilename == null) {
            return null;
        }
        int dotIndex = originalFilename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == originalFilename.length() - 1) {
            return null;
        }
        String ext = originalFilename.substring(dotIndex + 1).trim().toLowerCase(Locale.ROOT);
        return switch (ext) {
            case "jpg", "jpeg" -> ImageFormat.JPEG;
            case "png" -> ImageFormat.PNG;
            case "webp" -> ImageFormat.WEBP;
            default -> null;
        };
    }

    private ImageFormat detectFormatByMagicBytes(MultipartFile file) {
        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream in = file.getInputStream()) {
            bytesRead = in.readNBytes(header, 0, header.length);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_FILE", "無法讀取上傳的圖片檔案");
        }

        if (isJpeg(header, bytesRead)) {
            return ImageFormat.JPEG;
        }
        if (isPng(header, bytesRead)) {
            return ImageFormat.PNG;
        }
        if (isWebp(header, bytesRead)) {
            return ImageFormat.WEBP;
        }
        return null;
    }

    private boolean isJpeg(byte[] b, int len) {
        return len >= 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isPng(byte[] b, int len) {
        return len >= 8
                && (b[0] & 0xFF) == 0x89
                && (b[1] & 0xFF) == 0x50
                && (b[2] & 0xFF) == 0x4E
                && (b[3] & 0xFF) == 0x47
                && (b[4] & 0xFF) == 0x0D
                && (b[5] & 0xFF) == 0x0A
                && (b[6] & 0xFF) == 0x1A
                && (b[7] & 0xFF) == 0x0A;
    }

    private boolean isWebp(byte[] b, int len) {
        return len >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private enum ImageFormat {
        JPEG("jpg"),
        PNG("png"),
        WEBP("webp");

        private final String canonicalExtension;

        ImageFormat(String canonicalExtension) {
            this.canonicalExtension = canonicalExtension;
        }
    }
}
