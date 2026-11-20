package com.bookstore.document;

import com.bookstore.config.DocumentProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lưu/đọc/xoá tập tin PDF với key an toàn (chỉ UUID), thư mục tuỳ ý (docs/09 §2.2).
 */
class DocumentStorageServiceTest {

    @TempDir
    Path tempDir;

    private DocumentStorageService service() {
        return new DocumentStorageService(properties(DocumentProperties.PROVIDER_FS), disabledClient());
    }

    private DocumentProperties properties(String provider) {
        return new DocumentProperties(tempDir.toString(), 20L * 1024 * 1024, 40, provider, "", "", "documents");
    }

    private SupabaseStorageClient disabledClient() {
        return new SupabaseStorageClient(properties(DocumentProperties.PROVIDER_FS), new ObjectMapper());
    }

    @Test
    void luu_doi_su_dung_storage_key_theo_uuid() {
        DocumentStorageService service = service();

        UUID documentId = UUID.randomUUID();
        String key = service.storageKeyFor(documentId);

        service.store(documentId, "pdf-bytes".getBytes());
        assertThat(Files.exists(tempDir.resolve(key))).isTrue();
        assertThat(new String(service.read(documentId))).isEqualTo("pdf-bytes");
        assertThat(key).startsWith(documentId.toString()).endsWith(".pdf");
    }

    @Test
    void doc_file_khong_ton_tai_se_tra_loi() {
        assertThatThrownBy(() -> service().read(UUID.randomUUID()))
                .isInstanceOf(com.bookstore.common.exception.BadRequestException.class);
    }

    @Test
    void xoa_quyet_dinh_khong_con_file() {
        DocumentStorageService service = service();

        UUID documentId = UUID.randomUUID();
        service.store(documentId, "x".getBytes());
        service.deleteQuietly(documentId);
        assertThat(Files.exists(tempDir.resolve(service.storageKeyFor(documentId)))).isFalse();
    }

    @Test
    void exists_va_existingIds_phan_anh_file_tren_dia() {
        DocumentStorageService service = service();

        UUID present = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        service.store(present, "x".getBytes());

        assertThat(service.exists(present)).isTrue();
        assertThat(service.exists(missing)).isFalse();
        assertThat(service.existingIds(List.of(present, missing))).containsExactly(present);
    }

    @Test
    void khong_cau_hinh_supabase_thi_provider_la_dia_local() {
        assertThat(properties("").storageProvider()).isEqualTo(DocumentProperties.PROVIDER_FS);
        assertThat(properties("").supabaseEnabled()).isFalse();
        assertThat(disabledClient().enabled()).isFalse();
    }

    @Test
    void co_url_va_key_thi_tu_dong_dung_supabase_storage() {
        DocumentProperties properties = new DocumentProperties(tempDir.toString(), 20L * 1024 * 1024, 40,
                "", "https://project.supabase.co", "service-role-key", "documents");

        assertThat(properties.storageProvider()).isEqualTo(DocumentProperties.PROVIDER_SUPABASE);
        assertThat(properties.supabaseEnabled()).isTrue();
    }

    @Test
    void parse_danh_sach_object_bo_qua_muc_rong() {
        ObjectMapper mapper = new ObjectMapper();
        String json = "[{\"name\":\"a.pdf\",\"id\":\"1\"},{\"name\":\"\"},{\"id\":\"2\"}]";

        Set<String> keys = SupabaseStorageClient.parseKeys(json, mapper);

        assertThat(keys).containsExactly("a.pdf");
        assertThat(SupabaseStorageClient.parseKeys(null, mapper)).isEmpty();
    }
}
