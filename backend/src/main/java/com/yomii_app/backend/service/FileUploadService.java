package com.yomii_app.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.UUID;

@Service
public class FileUploadService {
    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

    public Path getUploadDirectory() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public record ImageDimensions(int width, int height) {}

    // Chỉ đọc thông tin đầu file ảnh cục bộ, không giải mã ảnh hoặc gọi URL bên ngoài.
    public ImageDimensions chapterPageDimensions(String imageUrl) {
        if (imageUrl == null || !imageUrl.matches("/uploads/pages/[A-Za-z0-9][A-Za-z0-9._-]*\\.(?i:jpg|jpeg|png)")) {
            return null;
        }
        try {
            Path directory = getUploadDirectory().toRealPath();
            Path image = directory.resolve(imageUrl.substring("/uploads/".length())).toRealPath();
            if (!image.startsWith(directory.resolve("pages")) || !Files.isRegularFile(image)) return null;
            try (ImageInputStream input = new javax.imageio.stream.FileImageInputStream(image.toFile())) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) return null;
                var reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    return new ImageDimensions(reader.getWidth(0), reader.getHeight(0));
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException e) {
            return null;
        }
    }

    public String validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ảnh.");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("Ảnh không được lớn hơn 5 MB.");
        }

        String extension;
        // Đọc nội dung ảnh, không dựa vào tên file người dùng gửi lên
        try (InputStream input = file.getInputStream();
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new IllegalArgumentException("File ảnh không hợp lệ.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Chỉ được chọn ảnh JPG hoặc PNG.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput);
                String format = reader.getFormatName();
                if (format.equalsIgnoreCase("JPEG")) {
                    extension = "jpg";
                } else if (format.equalsIgnoreCase("PNG")) {
                    extension = "png";
                } else {
                    throw new IllegalArgumentException("Chỉ được chọn ảnh JPG hoặc PNG.");
                }
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > 20_000_000) {
                    throw new IllegalArgumentException("Ảnh quá lớn. Vui lòng chọn ảnh dưới 20 triệu điểm ảnh.");
                }
                reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Không đọc được ảnh. Vui lòng chọn file JPG hoặc PNG hợp lệ.");
        }

        return extension;
    }

    public String saveImage(MultipartFile file, String folder) {
        if (!folder.matches("covers|pages|avatars|backgrounds|banners")) {
            throw new IllegalArgumentException("Thư mục ảnh không hợp lệ.");
        }
        String extension = validateImage(file);

        // Dùng tên ngẫu nhiên, giữ nguyên chất lượng file ảnh gốc
        String fileName = UUID.randomUUID() + "." + extension;
        Path directory = getUploadDirectory().resolve(folder);
        Path destination = directory.resolve(fileName);
        try {
            Files.createDirectories(directory);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, destination);
            }
        } catch (IOException e) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw new IllegalStateException("Không lưu được ảnh vào thư mục uploads.", e);
        }
        return "/uploads/" + folder + "/" + fileName;
    }
    private static final Logger log = LoggerFactory.getLogger(FileUploadService.class);

    // Chỉ xóa file sau khi giao dịch hiện tại đã lưu thành công
    public void deleteImageAfterCommit(String imageUrl) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    deleteImage(imageUrl);
                } catch (RuntimeException e) {
                    // Dữ liệu đã lưu xong: lỗi dọn file chỉ ghi log, không báo thao tác thất bại
                    log.warn("Không xóa được ảnh cũ {}", imageUrl, e);
                }
            }
        });
    }

    // Xóa ảnh tải lên bị lỗi hoặc ảnh cũ không còn được dùng
    public void deleteImage(String imageUrl) {
        if (imageUrl == null || !imageUrl.matches("/uploads/(covers|pages|avatars|backgrounds)/[a-f0-9-]+\\.(jpg|png)")) {
            throw new IllegalArgumentException("Đường dẫn ảnh không hợp lệ.");
        }
        Path directory = getUploadDirectory();
        Path image = directory.resolve(imageUrl.substring("/uploads/".length())).normalize();
        if (!image.startsWith(directory)) {
            throw new IllegalArgumentException("Đường dẫn ảnh không hợp lệ.");
        }
        try {
            Files.deleteIfExists(image);
        } catch (IOException e) {
            throw new IllegalStateException("Không dọn được ảnh tải lên bị lỗi.", e);
        }
    }
}
