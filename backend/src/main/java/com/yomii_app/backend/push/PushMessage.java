package com.yomii_app.backend.push;

import java.util.Map;

// Một thông báo đẩy tới một máy (F11)
public record PushMessage(String to, String title, String body, Map<String, Object> data) {}
