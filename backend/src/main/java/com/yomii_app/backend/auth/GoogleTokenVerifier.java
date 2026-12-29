package com.yomii_app.backend.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Kiểm tra ID token Google bằng endpoint tokeninfo của Google.
// Client ID (web, Android, iOS) đặt trong YOMII_GOOGLE_CLIENT_IDS, cách nhau dấu phẩy; trống thì tắt đăng nhập Google.
@Component
public class GoogleTokenVerifier {
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    private final List<String> clientIds;
    private final RestClient google;

    public GoogleTokenVerifier(@Value("${app.google.client-ids:}") String clientIds,
                               @Value("${app.google.tokeninfo-url:https://oauth2.googleapis.com/tokeninfo}") String url) {
        this.clientIds = Arrays.stream(clientIds.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(5_000);
        timeouts.setReadTimeout(10_000);
        this.google = RestClient.builder().baseUrl(url).requestFactory(timeouts).build();
    }

    public record Identity(String subject, String email, String givenName, String familyName, String picture) {}

    public static class InvalidToken extends RuntimeException {
        public InvalidToken(String message) {
            super(message);
        }
    }

    public boolean enabled() {
        return !clientIds.isEmpty();
    }

    @SuppressWarnings("unchecked")
    public Identity verify(String idToken) {
        if (idToken == null || idToken.isBlank() || idToken.length() > 4096) throw new InvalidToken("Thiếu token Google.");
        Map<String, Object> claims;
        try {
            claims = google.get().uri(b -> b.queryParam("id_token", idToken).build()).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            throw new InvalidToken("Phiên đăng nhập Google không hợp lệ hoặc đã hết hạn.");
        }
        if (claims == null) throw new InvalidToken("Google không trả về thông tin tài khoản.");
        String aud = string(claims.get("aud"));
        if (!clientIds.contains(aud)) throw new InvalidToken("Token Google không dành cho ứng dụng Yomii.");
        if (!ISSUERS.contains(string(claims.get("iss")))) throw new InvalidToken("Token Google không hợp lệ.");
        long exp = parseLong(claims.get("exp"));
        if (exp <= Instant.now().getEpochSecond()) throw new InvalidToken("Phiên đăng nhập Google đã hết hạn.");
        if (!"true".equalsIgnoreCase(string(claims.get("email_verified")))) {
            throw new InvalidToken("Email Google chưa được xác minh.");
        }
        String sub = string(claims.get("sub"));
        String email = string(claims.get("email"));
        if (sub.isEmpty() || email.isEmpty()) throw new InvalidToken("Google không trả về email.");
        return new Identity(sub, email.toLowerCase(), blank(claims.get("given_name")), blank(claims.get("family_name")),
                blank(claims.get("picture")));
    }

    private static String string(Object value) {
        return value == null ? "" : value.toString().strip();
    }

    private static String blank(Object value) {
        String s = string(value);
        return s.isEmpty() ? null : s;
    }

    private static long parseLong(Object value) {
        try {
            return Long.parseLong(string(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
