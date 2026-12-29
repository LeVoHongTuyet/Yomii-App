package com.yomii_app.backend.ai;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

// Lỗi của các API AI trả về {"message": "..."}; thông điệp đã viết sẵn cho người dùng (kể cả 502/503)
@RestControllerAdvice(assignableTypes = {AiController.class, com.yomii_app.backend.controller.AdminAiController.class,
        com.yomii_app.backend.writer.WriterController.class})
public class AiExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, Object>> status(ResponseStatusException exception) {
        String message = exception.getReason() == null ? "AI chưa trả lời được, thử lại sau nhé." : exception.getReason();
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadable() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "Dữ liệu gửi lên không đúng định dạng."));
    }
}
