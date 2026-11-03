package com.bookstore.config;

import com.bookstore.auth.JwtTokenService;
import com.bookstore.common.security.AuthenticatedUser;
import com.bookstore.user.User;
import com.bookstore.user.UserPresenceService;
import com.bookstore.user.UserRepository;
import com.bookstore.user.UserStatus;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Lọc JWT access token, tự nạp user mới nhất từ DB để kiểm tra trạng thái + quyền (docs/12 §2).
 * Token sai/hết hạn → giữ anonymous (filter chain trả 401 theo entry point).
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final UserRepository userRepository;
    private final UserPresenceService userPresenceService;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService, UserRepository userRepository,
                                   UserPresenceService userPresenceService) {
        this.jwtTokenService = jwtTokenService;
        this.userRepository = userRepository;
        this.userPresenceService = userPresenceService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER)) {
            String token = header.substring(BEARER.length());
            try {
                Claims claims = jwtTokenService.parseAccessToken(token);
                authenticate(claims, request);
            } catch (JwtException | IllegalArgumentException ex) {
                log.debug("Invalid/expired access token: {}", ex.getMessage());
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(Claims claims, HttpServletRequest request) {
        UUID userId = jwtTokenService.subject(claims);
        userRepository.findWithRolesById(userId).ifPresent(user -> {
            if (user.getStatus() != UserStatus.ACTIVE) {
                return;
            }
            Set<SimpleGrantedAuthority> authorities = new LinkedHashSet<>();
            user.getRoles().forEach(role -> {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getCode()));
                role.getPermissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p.getCode())));
            });
            com.bookstore.common.security.AuthenticatedUser principal =
                    new AuthenticatedUser(user.getId(), user.getEmail());
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, authorities);
            authentication.setDetails(new org.springframework.security.web.authentication
                    .WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            // Presence realtime: ghi nhận hoạt động (throttle ~1 phút, không bao giờ làm lỗi request).
            userPresenceService.touch(user.getId(), java.time.Instant.now());
            // Nhật ký hoạt động do AuditRequestFilter ghi SAU khi request xử lý xong:
            // lúc này đã biết mã HTTP thành công/thất bại, và các service đã có
            // cơ hội ghi log nghiệp vụ cụ thể nên sẽ không bị ghi trùng (V54).
        });
    }
}