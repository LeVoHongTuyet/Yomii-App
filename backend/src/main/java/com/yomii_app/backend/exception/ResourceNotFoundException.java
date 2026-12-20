package com.yomii_app.backend.exception;

// Giữ tương thích với các form đang bắt IllegalArgumentException.
public class ResourceNotFoundException extends IllegalArgumentException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
