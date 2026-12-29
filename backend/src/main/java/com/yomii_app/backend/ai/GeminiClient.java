package com.yomii_app.backend.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;

// Gọi Gemini API (generateContent). Key để trong backend/.env (YOMII_GEMINI_API_KEY), không commit.
// Thiếu key thì các chức năng AI tự tắt: không tóm tắt, không kiểm duyệt bằng AI.
@Component
public class GeminiClient {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final RestClient http;
    private final String apiKey;
    private final String model;

    public GeminiClient(@Value("${app.ai.gemini-api-key:}") String apiKey,
                        @Value("${app.ai.gemini-model:gemini-3.5-flash-lite}") String model,
                        @Value("${app.ai.gemini-url:https://generativelanguage.googleapis.com/v1beta}") String url) {
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(5_000);
        timeouts.setReadTimeout(30_000);
        this.http = RestClient.builder().baseUrl(url).requestFactory(timeouts).build();
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.model = model.strip();
    }

    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public static class AiException extends RuntimeException {
        public AiException(String message) { super(message); }
    }

    // Gọi AI ở chế độ JSON và đọc kết quả thành Map/List. JSON hỏng thì báo lỗi AI.
    public Object generateJson(String system, String prompt) {
        String text = generate(system, prompt, true).replaceAll("^```(?:json)?\\s*|\\s*```$", "");
        try {
            return JSON.readValue(text, Object.class);
        } catch (RuntimeException e) {
            throw new AiException("AI trả lời sai định dạng.");
        }
    }

    // Gửi kèm một ảnh (ví dụ ảnh bìa) để AI xem, trả JSON
    public Object generateJsonWithImage(String system, String prompt, byte[] image, String mimeType) {
        List<Map<String, Object>> parts = List.of(
                Map.of("inline_data", Map.of("mime_type", mimeType, "data", java.util.Base64.getEncoder().encodeToString(image))),
                Map.of("text", prompt));
        String text = generate(system, parts, true).replaceAll("^```(?:json)?\\s*|\\s*```$", "");
        try {
            return JSON.readValue(text, Object.class);
        } catch (RuntimeException e) {
            throw new AiException("AI trả lời sai định dạng.");
        }
    }

    // Trả về chữ model viết ra (bỏ phần "suy nghĩ" nếu có). json=true thì yêu cầu trả đúng JSON.
    public String generate(String system, String prompt, boolean json) {
        return generate(system, List.of(Map.of("text", prompt)), json);
    }

    private String generate(String system, List<? extends Map<String, ?>> userParts, boolean json) {
        if (!enabled()) throw new AiException("Chưa cấu hình AI.");
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("temperature", json ? 0 : 0.4);
        if (json) config.put("responseMimeType", "application/json");
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", system))),
                "contents", List.of(Map.of("role", "user", "parts", userParts)),
                "generationConfig", config);
        Map<?, ?> reply = call(body, true);
        StringBuilder text = new StringBuilder();
        if (reply != null && reply.get("candidates") instanceof List<?> candidates && !candidates.isEmpty()
                && candidates.get(0) instanceof Map<?, ?> first
                && first.get("content") instanceof Map<?, ?> content
                && content.get("parts") instanceof List<?> parts) {
            for (Object part : parts) {
                if (part instanceof Map<?, ?> p && !Boolean.TRUE.equals(p.get("thought")) && p.get("text") instanceof String s) {
                    text.append(s);
                }
            }
        }
        if (text.isEmpty()) throw new AiException("AI không trả lời.");
        return text.toString().strip();
    }

    // Gemini hay báo quá tải (503) hoặc vượt lượt/phút (429) trong chốc lát: thử lại một lần sau 2 giây
    private Map<?, ?> call(Map<String, Object> body, boolean retry) {
        try {
            return http.post().uri("/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve().body(Map.class);
        } catch (org.springframework.web.client.RestClientResponseException e) {
            int code = e.getStatusCode().value();
            if (retry && (code == 429 || code >= 500)) {
                try {
                    Thread.sleep(2_000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AiException("Không gọi được dịch vụ AI.");
                }
                return call(body, false);
            }
            throw new AiException("Không gọi được dịch vụ AI.");
        } catch (RuntimeException e) {
            // Không đưa thông điệp gốc ra ngoài (có thể chứa URL, chi tiết tài khoản)
            throw new AiException("Không gọi được dịch vụ AI.");
        }
    }
}
