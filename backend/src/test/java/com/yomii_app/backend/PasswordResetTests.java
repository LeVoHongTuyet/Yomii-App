package com.yomii_app.backend;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.ResetCodeSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reset;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        // Không bao giờ gửi email thật qua Brevo khi chạy test, kể cả khi backend/.env có key
        "app.mail.brevo-api-key="
})
@Import(PasswordResetTests.Outbox.class)
@Transactional
class PasswordResetTests {
    @Autowired WebApplicationContext context;
    @Autowired Outbox outbox;
    List<String> sent;
    MockMvc mvc;

    @TestConfiguration
    static class Outbox {
        final List<String> codes = new ArrayList<>();

        @Bean ResetCodeSender capturingSender() {
            return new ResetCodeSender() {
                @Override public void send(User user, String code, int minutes) {
                    if (user.getEmail().startsWith("down")) throw new IllegalStateException("Brevo down");
                    codes.add(user.getEmail() + ":" + code);
                }

                // Mã xác minh email lúc đăng ký không tính vào hộp thư đặt lại mật khẩu
                @Override public void sendVerification(User user, String code, int minutes) {}
            };
        }
    }

    @BeforeEach void setUp() throws Exception {
        sent = outbox.codes;
        sent.clear();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'forgetful','email':'Forget@Example.com','password':'old-pass-123'}")))
                .andExpect(status().isCreated());
    }

    private static String json(String text) {
        return text.replace('\'', '"');
    }

    private ResultActions forgot(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'email':'" + email + "'}")));
    }

    private ResultActions reset(String code, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'email':'forget@example.com','code':'" + code + "','newPassword':'" + password + "'}")));
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'username':'forgetful','password':'" + password + "'}")));
    }

    private String lastCode() {
        String last = sent.get(sent.size() - 1);
        return last.substring(last.indexOf(':') + 1);
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test void resetCodeChangesThePasswordAndSignsIn() throws Exception {
        String oldToken = token(login("old-pass-123").andReturn().getResponse().getContentAsString());
        forgot("FORGET@example.com").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.validMinutes").value(15));
        assertEquals(1, sent.size());
        assertTrue(sent.get(0).matches("forget@example.com:\\d{6}"));

        String body = reset(lastCode(), "new-pass-456").andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("forgetful"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/profile").header("Authorization", "Bearer " + token(body)))
                .andExpect(status().isOk());
        // Token cũ hết hiệu lực, mật khẩu cũ không dùng được nữa
        mvc.perform(get("/api/v1/profile").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        login("old-pass-123").andExpect(status().isUnauthorized());
        login("new-pass-456").andExpect(status().isOk());
        // Mã chỉ dùng một lần
        reset(lastCode(), "other-pass-789").andExpect(status().isBadRequest());
    }

    @Test void unknownEmailsLookTheSameAndSendNothing() throws Exception {
        forgot("nobody@example.com").andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").exists());
        assertEquals(0, sent.size());
        forgot("not-an-email").andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'email':'nobody@example.com','code':'123456','newPassword':'new-pass-456'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mã không đúng hoặc đã hết hạn."));
    }

    @Test void mailFailureReportsAnErrorAndAllowsRetryAtOnce() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'mailless','email':'down@example.com','password':'old-pass-123'}")))
                .andExpect(status().isCreated());
        forgot("down@example.com").andExpect(status().isServiceUnavailable());
        forgot("down@example.com").andExpect(status().isServiceUnavailable());
        assertEquals(0, sent.size());
    }

    @Test void resendingTooSoonKeepsTheFirstCode() throws Exception {
        forgot("forget@example.com").andExpect(status().isAccepted());
        forgot("forget@example.com").andExpect(status().isAccepted());
        assertEquals(1, sent.size());
    }

    @Test void tooManyWrongCodesBurnTheCode() throws Exception {
        forgot("forget@example.com");
        String code = lastCode();
        for (int i = 1; i < 5; i++) {
            reset(wrong(code), "new-pass-456").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Mã không đúng hoặc đã hết hạn."));
        }
        reset(wrong(code), "new-pass-456").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nhập sai mã quá nhiều lần. Vui lòng gửi lại mã mới."));
        reset(code, "new-pass-456").andExpect(status().isBadRequest());
        login("old-pass-123").andExpect(status().isOk());
    }

    @Test void newPasswordAndCodeAreValidated() throws Exception {
        forgot("forget@example.com");
        reset(lastCode(), "short").andExpect(status().isBadRequest());
        reset("12ab56", "new-pass-456").andExpect(status().isBadRequest());
        // Lỗi kiểm tra dữ liệu không làm mất mã
        reset(lastCode(), "new-pass-456").andExpect(status().isOk());
    }

    private static String token(String body) {
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(match.find());
        return match.group(1);
    }
}
