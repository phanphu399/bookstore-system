package com.bookstore.audit;

import com.bookstore.common.security.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Bộ ghi nhật ký dự phòng (V54) — chạy SAU {@code JwtAuthenticationFilter}, ngay sau khi
 * request đã xử lý xong.
 * <p>
 * Các service đã ghi log nghiệp vụ (BOOK_CREATED, ORDER_STATUS_UPDATED…) qua
 * {@link AuditService#record} thì request này được đánh dấu và bộ ghi này bỏ qua, nên
 * một thao tác chỉ có đúng một bản ghi. Mọi request còn lại (kể cả hành động ghi dữ
 * liệu mà chưa ghi log cụ thể) được ghi ở đây với mã {@link AuditActions#REQUEST} và
 * mô tả "METHOD /path", kèm SUCCESS/FAILED suy từ mã HTTP — đảm bảo không sót thao tác
 * nào mà vẫn không làm ồn.
 */
public class AuditRequestFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuditRequestFilter.class);

    private final AuditService auditService;

    public AuditRequestFilter(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // Người dùng đã được JwtAuthenticationFilter nạp vào SecurityContext trước bước này.
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID userId = null;
        String email = null;
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            userId = user.id();
            email = user.email();
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (userId != null) {
                try {
                    auditService.recordRequest(request, userId, email,
                            path(request), request.getMethod(), response.getStatus());
                } catch (RuntimeException ex) {
                    log.warn("Không ghi được nhật ký dự phòng cho {}: {}", request.getRequestURI(), ex.getMessage());
                }
            }
        }
    }

    private String path(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        String uri = request.getRequestURI();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
