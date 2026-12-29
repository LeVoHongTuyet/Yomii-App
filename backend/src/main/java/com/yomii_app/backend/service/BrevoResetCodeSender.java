package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

// Gửi mã quên mật khẩu qua API email giao dịch của Brevo (POST /v3/smtp/email).
// Chỉ bật khi có app.mail.brevo-api-key (YOMII_BREVO_API_KEY trong backend/.env).
// Địa chỉ gửi (YOMII_MAIL_SENDER_EMAIL) phải là sender đã xác minh trong tài khoản Brevo.
@Component
@ConditionalOnExpression("!'${app.mail.brevo-api-key:}'.isBlank()")
public class BrevoResetCodeSender implements ResetCodeSender {
    private final RestClient brevo;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;

    public BrevoResetCodeSender(@Value("${app.mail.brevo-api-key}") String apiKey,
                                @Value("${app.mail.brevo-url:https://api.brevo.com/v3/smtp/email}") String url,
                                @Value("${app.mail.sender-email:}") String senderEmail,
                                @Value("${app.mail.sender-name:Yomii}") String senderName) {
        if (senderEmail.isBlank()) {
            throw new IllegalStateException("Cần đặt YOMII_MAIL_SENDER_EMAIL (sender đã xác minh trên Brevo).");
        }
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(5_000);
        timeouts.setReadTimeout(10_000);
        this.brevo = RestClient.builder().baseUrl(url).requestFactory(timeouts).build();
        this.apiKey = apiKey.strip();
        this.senderEmail = senderEmail.strip();
        this.senderName = senderName;
    }

    @Override
    public void sendVerification(User user, String code, int validMinutes) {
        String name = user.getUsername();
        String text = "Xin chào " + name + ",\n\n"
                + "Mã xác minh email Yomii của bạn là: " + code + "\n"
                + "Mã dùng được trong " + validMinutes + " phút.\n\n"
                + "Nếu bạn không tạo tài khoản Yomii, hãy bỏ qua email này.\n";
        String html = "<div style=\"font-family:Arial,sans-serif;color:#2b1736;max-width:480px\">"
                + "<h2 style=\"color:#7014b0\">Xác minh email Yomii</h2>"
                + "<p>Xin chào " + escape(name) + ",</p>"
                + "<p>Mã xác minh email của bạn là:</p>"
                + "<p style=\"font-size:32px;font-weight:bold;letter-spacing:6px;color:#7014b0\">" + code + "</p>"
                + "<p>Mã dùng được trong " + validMinutes + " phút.</p>"
                + "<p style=\"color:#765574\">Nếu bạn không tạo tài khoản Yomii, hãy bỏ qua email này.</p></div>";
        mail(user, "Mã xác minh email Yomii: " + code, text, html);
    }

    private void mail(User user, String subject, String text, String html) {
        brevo.post()
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "sender", Map.of("email", senderEmail, "name", senderName),
                        "to", List.of(Map.of("email", user.getEmail(), "name", user.getUsername())),
                        "subject", subject,
                        "textContent", text,
                        "htmlContent", html))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void send(User user, String code, int validMinutes) {
        String name = user.getUsername();
        String text = "Xin chào " + name + ",\n\n"
                + "Mã đặt lại mật khẩu Yomii của bạn là: " + code + "\n"
                + "Mã dùng được trong " + validMinutes + " phút và chỉ dùng một lần.\n\n"
                + "Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này. Mật khẩu hiện tại vẫn giữ nguyên.\n";
        String html = "<div style=\"font-family:Arial,sans-serif;color:#2b1736;max-width:480px\">"
                + "<h2 style=\"color:#7014b0\">Đặt lại mật khẩu Yomii</h2>"
                + "<p>Xin chào " + escape(name) + ",</p>"
                + "<p>Mã đặt lại mật khẩu của bạn là:</p>"
                + "<p style=\"font-size:32px;font-weight:bold;letter-spacing:6px;color:#7014b0\">" + code + "</p>"
                + "<p>Mã dùng được trong " + validMinutes + " phút và chỉ dùng một lần.</p>"
                + "<p style=\"color:#765574\">Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này. "
                + "Mật khẩu hiện tại vẫn giữ nguyên.</p></div>";
        brevo.post()
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "sender", Map.of("email", senderEmail, "name", senderName),
                        "to", List.of(Map.of("email", user.getEmail(), "name", name)),
                        "subject", "Mã đặt lại mật khẩu Yomii: " + code,
                        "textContent", text,
                        "htmlContent", html))
                .retrieve()
                .toBodilessEntity();
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
