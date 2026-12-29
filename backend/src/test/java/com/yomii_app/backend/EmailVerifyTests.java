package com.yomii_app.backend;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.service.ResetCodeSender;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Xác minh email khi đăng ký: có gửi mail thì tài khoản mới phải xác minh mới nhận xu, đăng truyện
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:emailverify;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Import(EmailVerifyTests.Outbox.class)
@Transactional
class EmailVerifyTests {
    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @Autowired Outbox outbox;
    MockMvc mvc;

    @TestConfiguration
    static class Outbox {
        final List<String> codes = new ArrayList<>();

        @Bean ResetCodeSender capturingSender() {
            return new ResetCodeSender() {
                @Override public void send(User user, String code, int minutes) {}
                @Override public void sendVerification(User user, String code, int minutes) {
                    codes.add(user.getUsername() + ":" + code);
                }
            };
        }
    }

    @BeforeEach void setUp() {
        outbox.codes.clear();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    static String json(String text) {
        return text.replace('\'', '"');
    }

    String register(String name) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','email':'" + name + "@example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'" + name + "','password':'example-pass-1'}")))
                .andReturn().getResponse().getContentAsString();
        var match = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(match.find(), body);
        return "Bearer " + match.group(1);
    }

    String lastCode(String name) {
        for (int i = outbox.codes.size() - 1; i >= 0; i--) {
            if (outbox.codes.get(i).startsWith(name + ":")) return outbox.codes.get(i).substring(name.length() + 1);
        }
        fail("Không có mã cho " + name);
        return null;
    }

    @Test
    void newAccountMustVerifyBeforeEarningCoins() throws Exception {
        String token = register("verify_me");
        String code = lastCode("verify_me");
        mvc.perform(get("/api/v1/profile").header("Authorization", token)).andExpect(jsonPath("$.emailVerified").value(false));
        mvc.perform(get("/api/v1/profile/email").header("Authorization", token))
                .andExpect(jsonPath("$.verified").value(false)).andExpect(jsonPath("$.required").value(true));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message", containsString("xác minh email")));
        mvc.perform(post("/api/v1/writer/register").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'penName':'Chưa Xác Minh','agreed':true}")))
                .andExpect(status().isForbidden());

        // Gửi lại ngay thì bị chặn một phút
        mvc.perform(post("/api/v1/profile/email/send-code").header("Authorization", token))
                .andExpect(status().isTooManyRequests());
        String wrong = code.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/api/v1/profile/email/verify").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'" + wrong + "'}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Mã không đúng."));
        mvc.perform(post("/api/v1/profile/email/verify").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'" + code + "'}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/profile/email/send-code").header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooManyWrongCodesBurnTheCodeAndOldAccountsAreTrusted() throws Exception {
        String token = register("guess_me");
        String code = lastCode("guess_me");
        String wrong = code.equals("123456") ? "654321" : "123456";
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/api/v1/profile/email/verify").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content(json("{'code':'" + wrong + "'}"))).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v1/profile/email/verify").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'" + wrong + "'}")))
                .andExpect(jsonPath("$.message", containsString("quá nhiều lần")));
        // Mã đúng cũng không dùng được nữa
        mvc.perform(post("/api/v1/profile/email/verify").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'code':'" + code + "'}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("hết hạn")));

        // Tài khoản cũ (cột trống) coi như đã xác minh
        String old = register("old_account");
        User user = entities.createQuery("select u from User u where u.username = 'old_account'", User.class).getSingleResult();
        user.setEmailVerified(null);
        entities.flush();
        mvc.perform(post("/api/v1/wallet/checkin").header("Authorization", old)).andExpect(status().isOk());
    }
}
