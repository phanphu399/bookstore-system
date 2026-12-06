package com.bookstore.config;

import com.bookstore.audit.AuditRequestFilter;
import com.bookstore.audit.AuditService;
import com.bookstore.auth.JwtProperties;
import com.bookstore.auth.JwtTokenService;
import com.bookstore.common.exception.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Cấu hình bảo mật (docs/12): stateless JWT, CORS theo {@code APP_CORS_ALLOWED_ORIGINS},
 * phân quyền theo ROLE/permission, response lỗi chuẩn ApiError.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public JwtTokenService jwtTokenService(JwtProperties props) {
        return new JwtTokenService(props);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationFilter jwtAuthFilter,
                                                   ObjectMapper objectMapper,
                                                   AppProperties appProperties,
                                                   AuthenticationSuccessHandler googleOAuth2SuccessHandler,
                                                   AuthenticationFailureHandler googleOAuth2FailureHandler,
                                                   AuditService auditService) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource(appProperties)))
                // Header bảo mật (docs/12 §7): chống clickjacking, ép HTTPS, chặn
                // inline object/base-tag, giới hạn referrer + quyền thiết bị.
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(policy -> policy
                                .policy("geolocation=(), microphone=(), camera=()"))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000))
                        // CSP tối thiểu nhưng an toàn: không chặn tài nguyên cùng miền
                        // (Swagger UI vẫn chạy), chỉ khoá khung nhúng/base-tag/object/form.
                        .contentSecurityPolicy(csp -> csp
                                .policyDirectives("frame-ancestors 'none'; base-uri 'self'; "
                                        + "object-src 'none'; form-action 'self'")))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // OAuth2 login với Google: chuyển về frontend kèm token (docs/07 §3.4)
                .oauth2Login(oauth -> oauth
                        .successHandler(googleOAuth2SuccessHandler)
                        .failureHandler(googleOAuth2FailureHandler))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint(objectMapper))
                        .accessDeniedHandler(accessDeniedHandler(objectMapper)))
                .authorizeHttpRequests(auth -> auth
                        // Cho phép OPTIONS cho mọi preflight CORS
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Public: health/info + swagger, auth, đọc catalog + review của sách.
                        // /actuator/metrics KHÔNG còn public: chỉ ADMIN đọc được (xem dưới).
                        .requestMatchers("/actuator/health/**", "/actuator/info",
                                "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        // Các endpoint actuator còn lại (metrics, ...) chỉ ADMIN
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
.requestMatchers(HttpMethod.POST, "/api/auth/register",
                        "/api/auth/login", "/api/auth/refresh", "/api/auth/logout",
                        "/api/auth/verify-email", "/api/auth/resend-verification",
                        "/api/auth/send-register-otp", "/api/auth/forgot-password",
                        "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/google/url").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/books/**", "/api/categories/**",
                                "/api/authors/**", "/api/publishers/**").permitAll()
                        // Banner trang chủ: khách xem không cần đăng nhập (V61);
                        // ghi nhận lượt xem/click cũng public để đếm hiệu quả (V78)
                        .requestMatchers(HttpMethod.GET, "/api/banners").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/banners/*/view", "/api/banners/*/click").permitAll()
                        // CMS công khai: site settings + cấu hình trang chủ (V63-V65)
                        .requestMatchers(HttpMethod.GET,
                                "/api/public/**", "/api/site-settings").permitAll()
                        // Tìm kiếm ngữ nghĩa sách: public như đọc catalog
                        .requestMatchers(HttpMethod.POST, "/api/books/search/semantic").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/vouchers/featured", "/api/vouchers/claimable").permitAll()
                        // Kiểm tra mã khi khách vãng lai đặt hàng (không cần tài khoản)
                        .requestMatchers(HttpMethod.POST, "/api/vouchers/validate").permitAll()
                        // Cấu hình vận chuyển: public để checkout dự báo phí ship trước khi đặt hàng
                        .requestMatchers(HttpMethod.GET, "/api/shipping/settings").permitAll()
                        // Tài liệu PDF: quản trị (docs/12 §7)
                        .requestMatchers("/api/documents/**").hasAuthority("document:manage")
                        // AI advisor (bong bóng chat trang chủ/kho sách): cho phép khách
                        // vãng lai hỏi — vẫn bị rate-limit theo bucket riêng (docs/12 §7).
                        // PHẢI khai TRƯỚC matcher /api/ai/** bên dưới.
                        .requestMatchers(HttpMethod.POST,
                                "/api/ai/search", "/api/ai/search/stream",
                                "/api/ai/advisor").permitAll()
                        // Các endpoint AI còn lại (lịch sử hội thoại, feedback, RAG,
                        // đính kèm): bắt buộc đăng nhập + quyền ai:use (docs/12 §7)
                        .requestMatchers("/api/ai/**").hasAuthority("ai:use")
                        // Cart: khách hàng đã đăng nhập
                        .requestMatchers("/api/cart/**").authenticated()
                        // Đặt hàng + tra cứu cho khách vãng lai (không tài khoản, V60).
                        // PHẢI khai TRƯỚC các matcher POST/GET /api/orders/** bên dưới vì
                        // Spring khớp matcher đầu tiên — đặt sau sẽ bị nuốt mất bởi
                        // "order:write" (khách vãng lai không có quyền này) và
                        // GET /api/orders/* (chỉ ADMIN).
                        .requestMatchers(HttpMethod.POST, "/api/orders/guest").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orders/track").permitAll()
                        // Đơn hàng: tạo/huỷ/mua ngay theo quyền; xem của mình khi đã đăng nhập
                        .requestMatchers(HttpMethod.GET, "/api/orders/me/**").authenticated()
                        // Thao tác quản trị của đơn: chỉ ADMIN. Phải khai TRƯỚC
                        // POST /api/orders/** bên dưới vì khách cũng mang quyền order:write
                        // (cần để đặt hàng) — nếu không chặn riêng, khách gọi được
                        // đổi trạng thái hàng loạt của đơn người khác và đọc ghi chú nội bộ.
                        .requestMatchers(HttpMethod.POST, "/api/orders/batch/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/orders/*/internal-notes").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/internal-notes").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/orders/*/internal-notes/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/orders", "/api/orders/**").hasAuthority("order:write")
                        // Đổi trạng thái đơn CHỈ admin: khách cũng có order:write (để đặt
                        // hàng) nên nếu khớp theo authority thì khách gọi PATCH /{id}/status
                        // để huỷ/xác nhận/giao đơn của người khác. Endpoint duy nhất dưới
                        // PATCH /api/orders/** là đổi trạng thái (admin), không có của khách
                        // — khách dùng POST /{id}/cancel (kiểm tra chủ sở hữu ở service).
                        .requestMatchers(HttpMethod.PATCH, "/api/orders/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/orders/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/orders").hasRole("ADMIN")
                        // Template email: phải khai TRƯỚC /api/admin/** vì Spring dùng
                        // matcher khớp ĐẦU TIÊN — đặt sau sẽ bị matcher kia nuốt mất.
                        .requestMatchers("/api/admin/email-templates/**").hasAuthority("notification:manage")
                        .requestMatchers("/api/admin/media/**").hasAuthority("book:write")
                        // Dashboard quản trị
                        .requestMatchers("/api/admin/**").hasAuthority("dashboard:view")
                        // Sách: ghi cần book:write (nhưng tạo review cho sách chỉ cần đăng nhập)
                        .requestMatchers(HttpMethod.POST, "/api/books/*/reviews").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/books/**").hasAuthority("book:write")
                        .requestMatchers(HttpMethod.PUT, "/api/books/**").hasAuthority("book:write")
                        .requestMatchers(HttpMethod.DELETE, "/api/books/**").hasAuthority("book:write")
                        .requestMatchers(HttpMethod.PATCH, "/api/books/**").hasAuthority("book:write")
                        // Danh mục: ghi cần category:write
                        .requestMatchers(HttpMethod.POST, "/api/categories/**").hasAuthority("category:write")
                        .requestMatchers(HttpMethod.PUT, "/api/categories/**").hasAuthority("category:write")
                        .requestMatchers(HttpMethod.DELETE, "/api/categories/**").hasAuthority("category:write")
                        // Tác giả/NXB: đọc public; ghi cần book:write (docs/12 §7)
                        .requestMatchers(HttpMethod.POST, "/api/authors/**", "/api/publishers/**").hasAuthority("book:write")
                        .requestMatchers(HttpMethod.PUT, "/api/authors/**", "/api/publishers/**").hasAuthority("book:write")
                        .requestMatchers(HttpMethod.DELETE, "/api/authors/**", "/api/publishers/**").hasAuthority("book:write")
                        // Đánh giá: viết/xoá theo đăng nhập; xem đã duyệt là public
                        .requestMatchers(HttpMethod.POST, "/api/reviews/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/reviews/latest").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/reviews/**").authenticated()
                        // Người dùng: admin viết, khách xem hồ sơ
                        .requestMatchers("/api/users/**").hasAuthority("user:write")
                        .requestMatchers(HttpMethod.GET, "/api/me").authenticated()
                        .requestMatchers("/api/me/**").authenticated()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                // Nhật ký hoạt động dự phòng: chạy sau JwtAuthenticationFilter và ghi SAU
                // khi request xử lý xong, nên biết mã HTTP và không ghi trùng các log
                // nghiệp vụ đã được service ghi (V54). Không khai báo @Component để Spring
                // Boot không tự đăng ký filter này vào container chain (chạy sai thứ tự).
                .addFilterAfter(new AuditRequestFilter(auditService), JwtAuthenticationFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties appProperties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", buildCorsConfiguration(appProperties));
        return source;
    }

    /**
     * Tách riêng khỏi bean để kiểm thử đơn vị ({@code CorsConfigurationTest}) mà không
     * cần dựng context Spring.
     *
     * <p>Quy tắc bảo mật: KHÔNG bao giờ bật {@code allowCredentials} cùng lúc với
     * origin wildcard ({@code *}) — đây là cấu hình dễ bị lạm dụng. Khi cấu hình chứa
     * {@code *}, ta tắt credentials và ghi cảnh báo để buộc khai domain cụ thể.
     */
    CorsConfiguration buildCorsConfiguration(AppProperties appProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = appProperties.cors().allowedOrigins();
        boolean wildcard = origins == null || origins.isEmpty();
        if (origins != null) {
            for (String origin : origins) {
                if (origin == null) {
                    continue;
                }
                String trimmed = origin.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if ("*".equals(trimmed)) {
                    wildcard = true;
                } else {
                    configuration.addAllowedOrigin(trimmed);
                }
            }
        }
        configuration.addAllowedOriginPattern("https://*.vercel.app");
        if (wildcard) {
            configuration.addAllowedOriginPattern("*");
            configuration.setAllowCredentials(false);
            log.warn("CORS: cấu hình origin chứa '*' → đã TẮT allow-credentials. "
                    + "Đặt APP_CORS_ALLOWED_ORIGINS thành danh sách domain cụ thể để bật lại.");
        } else {
            configuration.setAllowCredentials(true);
        }
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Authorization", "X-Request-Id"));
        configuration.setMaxAge(3600L);
        return configuration;
    }

    private AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper objectMapper) {
        return (request, response, ex) -> writeError(objectMapper, response,
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Vui lòng đăng nhập để tiếp tục.");
    }

    private AccessDeniedHandler accessDeniedHandler(ObjectMapper objectMapper) {
        return (request, response, ex) -> writeError(objectMapper, response,
                HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện hành động này.");
    }

    private void writeError(ObjectMapper objectMapper, jakarta.servlet.http.HttpServletResponse response,
                            HttpStatus status, String code, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(),
                new ApiError(null, Instant.now(), status.value(), code, message, null));
    }
}