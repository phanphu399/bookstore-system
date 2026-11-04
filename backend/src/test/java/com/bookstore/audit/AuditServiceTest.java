package com.bookstore.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(auditLogRepository);
    }

    @Test
    @DisplayName("loginFailed: ghi LOGIN_FAILED kèm email, lý do và mô tả tiếng Việt")
    void loginFailed() {
        service.loginFailed("a@b.com", "WRONG_PASSWORD");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getAction()).isEqualTo(AuditActions.LOGIN_FAILED);
        assertThat(saved.getEmail()).isEqualTo("a@b.com");
        assertThat(saved.getMetadata()).isEqualTo("WRONG_PASSWORD");
        assertThat(saved.getStatus()).isEqualTo(AuditActions.STATUS_FAILED);
        assertThat(saved.getResource()).isEqualTo(AuditActions.RESOURCE_AUTH);
        assertThat(saved.getDescription()).isEqualTo("Đăng nhập thất bại: sai mật khẩu");
    }

    @Test
    @DisplayName("record: thao tác nghiệp vụ lưu resource/status/mô tả của V54")
    void recordSemanticEntry() {
        UUID userId = UUID.randomUUID();

        service.record(AuditActions.ORDER_STATUS_UPDATED, userId, "u@x.com",
                AuditActions.RESOURCE_ORDER, AuditActions.STATUS_SUCCESS,
                "Cập nhật trạng thái đơn SO-1", "orderId=1");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getAction()).isEqualTo(AuditActions.ORDER_STATUS_UPDATED);
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getResource()).isEqualTo(AuditActions.RESOURCE_ORDER);
        assertThat(saved.getStatus()).isEqualTo(AuditActions.STATUS_SUCCESS);
        assertThat(saved.getDescription()).isEqualTo("Cập nhật trạng thái đơn SO-1");
    }

    @Test
    @DisplayName("record: lỗi ghi DB bị nuốt, không làm hỏng request")
    void recordSwallowsRepositoryError() {
        doThrow(new RuntimeException("db down")).when(auditLogRepository).save(any());

        assertThatCode(() -> service.logout(UUID.randomUUID(), "u@x.com"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Bản ghi dự phòng bị bỏ qua khi request đã có log nghiệp vụ")
    void recordRequestSkipsExplicitlyLoggedRequest() {
        service.recordRequest(requestWithExplicitAudit(true), UUID.randomUUID(), "u@x.com",
                "/api/admin/books/1", "DELETE", 204);

        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("Bản ghi dự phòng: thao tác ghi dữ liệu luôn được ghi kèm SUCCESS/FAILED")
    void recordRequestAlwaysLogsWrites() {
        HttpServletRequest request = requestWithExplicitAudit(false);
        UUID userId = UUID.randomUUID();

        service.recordRequest(request, userId, "u@x.com", "/api/admin/books/1", "DELETE", 204);
        service.recordRequest(request, userId, "u@x.com", "/api/admin/books/1", "POST", 500);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(0).getAction()).isEqualTo(AuditActions.REQUEST);
        assertThat(captor.getAllValues().get(0).getStatus()).isEqualTo(AuditActions.STATUS_SUCCESS);
        assertThat(captor.getAllValues().get(0).getDescription()).isEqualTo("Xoá sách");
        assertThat(captor.getAllValues().get(0).getMetadata()).isEqualTo("DELETE /api/admin/books/1");
        assertThat(captor.getAllValues().get(1).getStatus()).isEqualTo(AuditActions.STATUS_FAILED);
    }

    @Test
    @DisplayName("Bản ghi dự phòng: thao tác đọc bị throttle theo người dùng + đường dẫn")
    void recordRequestThrottlesReads() {
        HttpServletRequest request = requestWithExplicitAudit(false);
        UUID userId = UUID.randomUUID();

        service.recordRequest(request, userId, "u@x.com", "/api/books?page=1", "GET", 200);
        service.recordRequest(request, userId, "u@x.com", "/api/books?page=1", "GET", 200);
        // Người khác vẫn được ghi ngay.
        service.recordRequest(request, UUID.randomUUID(), "v@x.com", "/api/books?page=1", "GET", 200);

        verify(auditLogRepository, times(2)).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("Thao tác đọc bị lỗi vẫn phải ghi, không bị throttle nuốt mất")
    void recordRequestKeepsFailedReads() {
        HttpServletRequest request = requestWithExplicitAudit(false);
        UUID userId = UUID.randomUUID();

        // Cùng một người dùng, cùng một đường dẫn: lần đầu thành công bị throttle lần
        // hai, nhưng request lỗi sau đó phải còn được lưu để bộ lọc "Thất bại" có dữ liệu.
        service.recordRequest(request, userId, "u@x.com", "/api/orders", "GET", 200);
        service.recordRequest(request, userId, "u@x.com", "/api/orders", "GET", 500);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(0).getStatus()).isEqualTo(AuditActions.STATUS_SUCCESS);
        assertThat(captor.getAllValues().get(1).getStatus()).isEqualTo(AuditActions.STATUS_FAILED);
    }

    @Test
    @DisplayName("Nhiều lần đọc lỗi liên tiếp thì không bị throttle bỏ sót")
    void recordRequestKeepsEveryFailedRead() {
        HttpServletRequest request = requestWithExplicitAudit(false);
        UUID userId = UUID.randomUUID();

        service.recordRequest(request, userId, "u@x.com", "/api/books", "GET", 404);
        service.recordRequest(request, userId, "u@x.com", "/api/books", "GET", 404);
        service.recordRequest(request, userId, "u@x.com", "/api/books", "GET", 404);

        verify(auditLogRepository, times(3)).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("Mã lỗi 3xx vẫn tính là thành công")
    void redirectIsStillSuccess() {
        service.recordRequest(requestWithExplicitAudit(false), UUID.randomUUID(), "u@x.com",
                "/api/orders", "GET", 302);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AuditActions.STATUS_SUCCESS);
    }

    @Test
    @DisplayName("Trang nhật ký tự poll không tạo bản ghi dự phòng")
    void recordRequestSkipsAuditEndpoint() {
        service.recordRequest(requestWithExplicitAudit(false), UUID.randomUUID(), "admin@x.com",
                "/api/admin/audit-logs", "GET", 200);

        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("resourceOfPath: suy đúng nhóm tài nguyên từ đường dẫn API")
    void resourceOfPath() {
        assertThat(AuditService.resourceOfPath("/api/admin/orders/1")).isEqualTo(AuditActions.RESOURCE_ADMIN);
        assertThat(AuditService.resourceOfPath("/api/orders/1")).isEqualTo(AuditActions.RESOURCE_ORDER);
        assertThat(AuditService.resourceOfPath("/api/auth/refresh")).isEqualTo(AuditActions.RESOURCE_AUTH);
        assertThat(AuditService.resourceOfPath("/api/categories")).isEqualTo(AuditActions.RESOURCE_CATALOG);
        assertThat(AuditService.resourceOfPath("/api/unknown")).isEqualTo(AuditActions.RESOURCE_SHOP);
    }

    /** Mock request tối thiểu: AuditService chỉ cần biết request đã có log nghiệp vụ hay chưa. */
    private static HttpServletRequest requestWithExplicitAudit(boolean explicit) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute(AuditService.EXPLICIT_ATTR)).thenReturn(explicit ? Boolean.TRUE : null);
        return request;
    }
}
