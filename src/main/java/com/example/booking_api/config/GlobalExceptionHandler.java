package com.example.booking_api.config;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Bug #10: xử lý lỗi chung cho mọi API.
 *  - Lỗi validation (@Valid) trả 400 kèm "message" (đọc được) + "errors" {field: lỗi} để app hiển thị.
 *  - Mọi lỗi đều có dạng {"message": "..."} như các controller đang trả.
 *  - Không bao giờ trả câu SQL / stack trace cho client (chỉ ghi log).
 * Các controller tự try/catch vẫn giữ nguyên hành vi; lớp này chỉ bắt lỗi lọt ra ngoài.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static Map<String, Object> body(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("message", message);
        return m;
    }

    /** @Valid @RequestBody sai → 400 {"message": "Tên chủ tài khoản: không được để trống", "errors": {...}} */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        ex.getBindingResult().getGlobalErrors().forEach(ge -> errors.putIfAbsent(ge.getObjectName(), ge.getDefaultMessage()));

        String message = errors.isEmpty() ? "Dữ liệu không hợp lệ"
                : errors.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; "));
        Map<String, Object> b = body(message);
        b.put("errors", errors);
        return ResponseEntity.badRequest().body(b);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex, HttpHeaders headers,
                                                                            HttpStatusCode status, WebRequest request) {
        String message = ex.getAllErrors().stream()
                .map(e -> e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(body(message.isBlank() ? "Dữ liệu không hợp lệ" : message));
    }

    /** Các lỗi chuẩn của Spring MVC (JSON sai, thiếu tham số, 404, 405, ResponseStatusException...) → {"message"} */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object b, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        String message = null;
        if (ex instanceof ErrorResponse er && er.getBody() != null) message = er.getBody().getDetail();
        if (message == null || message.isBlank()) {
            HttpStatus hs = HttpStatus.resolve(statusCode.value());
            message = hs != null ? hs.getReasonPhrase() : "Lỗi";
        }
        if (ex instanceof org.springframework.http.converter.HttpMessageNotReadableException) {
            message = "Dữ liệu gửi lên không đúng định dạng";
        }
        return ResponseEntity.status(statusCode).headers(headers).body(body(message));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(body(message));
    }

    /** @PreAuthorize từ chối → 403 (phải bắt riêng, nếu không sẽ rơi vào handler 500 bên dưới) */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body("Bạn không có quyền thực hiện thao tác này"));
    }

    /** Vi phạm ràng buộc DB (trùng unique, khóa ngoại...) → 409, KHÔNG lộ câu SQL */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body("Dữ liệu bị trùng hoặc đang được sử dụng, không thể thực hiện"));
    }

    /** Lỗi chưa lường trước → 500 với thông báo chung, chi tiết chỉ nằm trong log */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body("Lỗi hệ thống, vui lòng thử lại sau"));
    }
}
