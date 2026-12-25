package com.example.logistics.sender.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.UUID;

/** Giấy tờ nằm ngoài static/, chỉ tải được qua controller có phân quyền. */
@Component
public class DocumentStore {
    private final Path dir;

    DocumentStore(@Value("${app.upload-dir:uploads}") String dir) {
        this.dir = Path.of(dir);
    }

    public String save(MultipartFile file) {
        String original = String.valueOf(file.getOriginalFilename()).toLowerCase();
        String ext = original.substring(original.lastIndexOf('.') + 1);
        if (file.isEmpty() || !ext.matches("pdf|png|jpg|jpeg")) {
            throw new IllegalArgumentException("Attach a PDF, PNG or JPG document.");
        }
        if (!matchesContent(file, ext)) {
            throw new IllegalArgumentException("The file content is not a valid PDF, PNG or JPG document.");
        }
        String name = UUID.randomUUID() + "." + ext; // không dùng tên người dùng gửi lên
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, dir.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return name;
    }

    // đuôi file do người dùng đặt, nên so thêm các byte đầu
    private static boolean matchesContent(MultipartFile file, String ext) {
        String magic = switch (ext) {
            case "pdf" -> "255044462d"; // %PDF-
            case "png" -> "89504e470d0a1a0a";
            default -> "ffd8ff";
        };
        try (InputStream in = file.getInputStream()) {
            return HexFormat.of().formatHex(in.readNBytes(magic.length() / 2)).equals(magic);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Mở ngay trên trình duyệt. Nơi gọi phải kiểm tra quyền trước. */
    public ResponseEntity<Resource> open(String name) {
        Resource file = new FileSystemResource(dir.resolve(name));
        if (!file.exists()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(name).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"")
                .body(file);
    }
}
