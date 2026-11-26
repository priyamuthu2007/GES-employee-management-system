package com.employeehub.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentStorageService {
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png");
    private final Path root;

    public DocumentStorageService(@Value("${app.storage.location}") String location) throws IOException {
        this.root = Paths.get(location).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public StoredFile store(MultipartFile upload) throws IOException {
        return store(upload, false);
    }

    public StoredFile storeImage(MultipartFile upload) throws IOException {
        return store(upload, true);
    }

    private StoredFile store(MultipartFile upload, boolean imageOnly) throws IOException {
        if (upload.isEmpty()) throw new IllegalArgumentException("The selected file is empty.");
        if (upload.getSize() > MAX_BYTES) throw new IllegalArgumentException("File must be 10 MB or smaller.");
        String original = upload.getOriginalFilename() == null ? "" : upload.getOriginalFilename().replace('\\', '/');
        original = original.substring(original.lastIndexOf('/') + 1);
        int dot = original.lastIndexOf('.');
        if (dot < 1) throw new IllegalArgumentException("Only PDF, JPG, JPEG and PNG files are allowed.");
        String extension = original.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) throw new IllegalArgumentException("Only PDF, JPG, JPEG and PNG files are allowed.");
        if (imageOnly && !Set.of("jpg", "jpeg", "png").contains(extension))
            throw new IllegalArgumentException("Profile photographs must be JPG, JPEG or PNG files.");
        byte[] bytes = upload.getBytes();
        if (!matchesSignature(bytes, extension)) throw new IllegalArgumentException("File content does not match its extension.");
        String key = UUID.randomUUID() + "." + extension;
        Path destination = root.resolve(key).normalize();
        if (!destination.getParent().equals(root)) throw new IllegalArgumentException("Invalid file path.");
        Files.write(destination, bytes);
        return new StoredFile(key, extension);
    }

    public Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.getParent().equals(root)) throw new IllegalArgumentException("Invalid document key.");
        return path;
    }

    public boolean delete(String key) throws IOException {
        return Files.deleteIfExists(resolve(key));
    }

    private boolean matchesSignature(byte[] bytes, String extension) {
        return switch (extension) {
            case "pdf" -> bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
            case "jpg", "jpeg" -> bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
            case "png" -> bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                    && (bytes[4] & 0xff) == 0x0d && (bytes[5] & 0xff) == 0x0a && (bytes[6] & 0xff) == 0x1a && (bytes[7] & 0xff) == 0x0a;
            default -> false;
        };
    }
    public record StoredFile(String key, String extension) {}
}
