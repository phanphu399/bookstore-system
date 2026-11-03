package com.bookstore.document;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.DocumentProperties;
import com.bookstore.document.extraction.DocumentTextExtractor;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Lưu/đọc tập tin gốc của tài liệu (docs/09-rag-design.md §2.2).
 *
 * <p>Tên file trên đĩa sinh từ UUID + đuôi tệp gốc ({@code .pdf}/{@code .docx}/{@code .txt}),
 * không dùng tên gốc của người dùng — tránh path traversal. Không commit file vào repo;
 * thư mục lưu trữ nằm ngoài source ({@code storageRoot}, mặc định {@code ./data/documents},
 * đã nằm trong .gitignore).
 *
 * <p>Nguồn chuẩn là {@link SupabaseStorageClient} khi có cấu hình Supabase: đĩa local trên
 * hosting dùng đĩa ephemeral (Render) bị xoá sau mỗi lần deploy, khiến tài liệu mất file
 * gốc và không index lại được. Đĩa local vẫn được ghi để đọc nhanh và dự phòng offline.
 */
@Service
public class DocumentStorageService {

    private static final Logger log = LoggerFactory.getLogger(DocumentStorageService.class);

    private final DocumentProperties properties;
    private final SupabaseStorageClient supabase;
    private final Path root;

    public DocumentStorageService(DocumentProperties properties, SupabaseStorageClient supabase) {
        this.properties = properties;
        this.supabase = supabase;
        this.root = Path.of(properties.storageRoot()).toAbsolutePath().normalize();
    }

    public Path root() {
        return root;
    }

    /** storage_key mặc định (PDF) — dùng cho tài liệu cũ không lưu đuôi gốc. */
    public String storageKeyFor(UUID documentId) {
        return documentId + ".pdf";
    }

    /** storage_key theo đuôi tệp gốc; đuôi lạ quy về {@code .pdf} để an toàn. */
    public String storageKeyFor(UUID documentId, String originalName) {
        String extension = DocumentTextExtractor.extensionOf(originalName);
        if (!DocumentTextExtractor.SUPPORTED_EXTENSIONS.contains(extension)) {
            extension = ".pdf";
        }
        return documentId + extension;
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được thư mục lưu tài liệu: " + root, e);
        }
        if (supabase.enabled()) {
            supabase.ensureBucket();
            log.info("Lưu trữ tài liệu: Supabase Storage bucket '{}' (đĩa local {} chỉ làm cache)",
                    properties.supabaseBucket(), root);
        } else {
            log.warn("Đang lưu tài liệu trên đĩa local {} — mất dữ liệu khi deploy/restart. "
                    + "Đặt SUPABASE_URL + SUPABASE_SERVICE_ROLE_KEY để lưu bền vững.", root);
        }
    }

    public void store(UUID documentId, byte[] content) {
        store(storageKeyFor(documentId), content);
    }

    /**
     * Lưu tệp gốc: ghi đĩa local và (nếu có) đẩy lên Supabase Storage. Upload lên Supabase thất
     * bại thì báo lỗi ngay — không nhận tài liệu rồi âm thầm mất file khi deploy.
     */
    public void store(String storageKey, byte[] content) {
        try {
            Files.createDirectories(root);
            Files.write(root.resolve(storageKey), content,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new BadRequestException("DOCUMENT_STORAGE_ERROR", "Không thể lưu tài liệu.");
        }
        if (supabase.enabled()) {
            supabase.upload(storageKey, content);
        }
    }

    public byte[] read(UUID documentId) {
        return read(storageKeyFor(documentId));
    }

    /** Đọc tệp gốc: ưu tiên Supabase Storage (bền vững), sau đó mới tới đĩa local. */
    public byte[] read(String storageKey) {
        if (supabase.enabled()) {
            Optional<byte[]> stored = supabase.download(storageKey);
            if (stored.isPresent()) {
                return stored.get();
            }
            log.warn("Không có tệp trong Supabase Storage: {}", storageKey);
        }
        Path file = root.resolve(storageKey).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) {
            log.warn("Tập tin tài liệu không tồn tại: {}", file);
            throw new BadRequestException("DOCUMENT_STORAGE_ERROR", "Tập tin của tài liệu không tồn tại.");
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            log.warn("Đọc tệp tài liệu thất bại: {}", e.getMessage());
            throw new BadRequestException("DOCUMENT_STORAGE_ERROR", "Không thể đọc tập tin của tài liệu.");
        }
    }

    public boolean exists(UUID documentId) {
        return exists(storageKeyFor(documentId));
    }

    /** Còn file gốc để trích xuất lại không (dùng cho nhánh re-embed khi file đã mất). */
    public boolean exists(String storageKey) {
        if (existsOnDisk(storageKey)) {
            return true;
        }
        if (!supabase.enabled()) {
            return false;
        }
        try {
            return supabase.download(storageKey).isPresent();
        } catch (Exception ex) {
            log.warn("Không kiểm tra được tệp trên Supabase Storage: {}", ex.getMessage());
            return false;
        }
    }

    /**
     * Trong một danh sách tài liệu, trả về tập id còn file gốc — gọi Supabase Storage đúng
     * một lần cho cả trang (tránh N request) nên admin vẫn thấy cảnh báo "mất file gốc".
     */
    public Set<UUID> existingIds(Collection<UUID> documentIds) {
        Set<UUID> found = new HashSet<>();
        for (UUID id : documentIds) {
            if (existsOnDisk(storageKeyFor(id))) {
                found.add(id);
            }
        }
        if (!supabase.enabled() || documentIds.isEmpty()) {
            return found;
        }
        Set<String> keys = listRemoteKeysQuietly();
        for (UUID id : documentIds) {
            if (keys.contains(storageKeyFor(id))) {
                found.add(id);
            }
        }
        return found;
    }

    /** Như {@link #existingIds(Collection)} nhưng dùng đúng storage_key đã lưu của từng tài liệu. */
    public Set<UUID> existingIds(Map<UUID, String> keysById) {
        Set<UUID> found = new HashSet<>();
        Set<String> remoteKeys = supabase.enabled() ? listRemoteKeysQuietly() : Set.of();
        for (Map.Entry<UUID, String> entry : keysById.entrySet()) {
            String key = entry.getValue() == null ? storageKeyFor(entry.getKey()) : entry.getValue();
            if (existsOnDisk(key) || remoteKeys.contains(key)) {
                found.add(entry.getKey());
            }
        }
        return found;
    }

    public void deleteQuietly(UUID documentId) {
        deleteQuietly(storageKeyFor(documentId));
    }

    /** Xoá tập tin (best-effort) khi xoá tài liệu. */
    public void deleteQuietly(String storageKey) {
        if (supabase.enabled()) {
            supabase.delete(storageKey);
        }
        deleteQuietlyOnDisk(storageKey);
    }

    private void deleteQuietlyOnDisk(String storageKey) {
        try {
            Files.deleteIfExists(root.resolve(storageKey));
        } catch (IOException e) {
            log.warn("Xoá file tài liệu thất bại (best-effort): {}", e.getMessage());
        }
    }

    private Set<String> listRemoteKeysQuietly() {
        try {
            return supabase.listKeys();
        } catch (Exception ex) {
            log.warn("Không kiểm tra được danh sách tệp trên Supabase Storage: {}", ex.getMessage());
            return Set.of();
        }
    }

    private boolean existsOnDisk(String storageKey) {
        Path file = root.resolve(storageKey).normalize();
        return file.startsWith(root) && Files.exists(file);
    }
}
