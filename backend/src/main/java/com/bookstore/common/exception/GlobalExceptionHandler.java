package com.bookstore.common.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.List;

/**
 * Bắt lỗi toàn cục, không leak stack trace ra client (docs/12-security.md §9).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String REQUEST_ID = "requestId";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<ApiError.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(f -> new ApiError.FieldError(f.getField(), f.getDefaultMessage()))
                .toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu không hợp lệ", fieldErrors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PARAM",
                "Tham số '" + ex.getName() + "' không hợp lệ.", null);
    }

    /** Thiếu query param bắt buộc (vd: ?orderNumber=) → 400 rõ ràng thay vì 500 chung chung. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException ex) {
        return error(HttpStatus.BAD_REQUEST, "MISSING_PARAM",
                "Thiếu tham số '" + ex.getParameterName() + "' trong yêu cầu.", null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation [requestId={}]", currentRequestId(), ex);
        return error(HttpStatus.CONFLICT, "DATA_CONFLICT",
                "Dữ liệu đang bị tham chiếu hoặc vi phạm ràng buộc.", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex) {
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện hành động này.", null);
    }

    @ExceptionHandler(RateLimitException.class)
    ResponseEntity<ApiError> handleRateLimit(RateLimitException ex) {
        log.warn("Rate limit [requestId={}] retryAfter={}s", currentRequestId(), ex.getRetryAfterSeconds());
        ApiError body = new ApiError(currentRequestId(), Instant.now(),
                HttpStatus.TOO_MANY_REQUESTS.value(), ex.getCode(), ex.getMessage(), null);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(ex.getRetryAfterSeconds()))
                .body(body);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> handleApi(ApiException ex) {
        if (ex.getStatus().is4xxClientError()) {
            log.warn("Business error [requestId={}] code={} message={}",
                    currentRequestId(), ex.getCode(), ex.getMessage());
        } else {
            log.error("Business error [requestId={}] code={}", currentRequestId(), ex.getCode(), ex);
        }
        return error(ex.getStatus(), ex.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> handleNotFound(NoResourceFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy tài nguyên.", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "Phương thức " + ex.getMethod() + " không được hỗ trợ cho tài nguyên này.", null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body [requestId={}]", currentRequestId());
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_JSON",
                "Nội dung yêu cầu không đúng định dạng (JSON).", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Content-Type không được hỗ trợ.", null);
    }

    /**
     * {@code PageRequest.of(page, 0)} (size &le; 0) ném {@link IllegalArgumentException}.
     * Không bắt riêng thì mọi {@code ?size=0} biến thành 500 thay vì 400 như các tham số sai khác.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Illegal argument [requestId={}] {}", currentRequestId(), ex.getMessage());
        return error(HttpStatus.BAD_REQUEST, "INVALID_PARAM", "Tham số không hợp lệ.", null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> handleGeneric(Exception ex) {
        log.error("Unexpected error [requestId={}]", currentRequestId(), ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Đã xảy ra lỗi không mong muốn trong hệ thống.", null);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message,
                                           List<ApiError.FieldError> fieldErrors) {
        ApiError body = new ApiError(
                currentRequestId(),
                Instant.now(),
                status.value(),
                code,
                message,
                fieldErrors);
        return ResponseEntity.status(status).body(body);
    }

    private String currentRequestId() {
        String id = MDC.get(REQUEST_ID);
        return id != null ? id : "unknown";
    }
}