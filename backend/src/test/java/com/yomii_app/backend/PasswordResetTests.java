package com.yomii_app.backend;

import com.yomii_app.backend.api.PasswordResetMailer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reset;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads"
})
@Transactional
class PasswordResetTests {
    @Autowired WebApplicationContext context;
    @MockitoBean PasswordResetMailer mailer;
    @Autowired com.yomii_app.backend.repository.PasswordResetRepository resets;
    MockMvc mvc;

    @BeforeEach void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        post("/auth/register", "{'username':'reader1','email':'reader1@example.com','password':'old-pass-123'}")
                .andExpect(status().isCreated());
    }

    private ResultActions post(String path, String body) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1" + path).contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"')));
    }

    private String field(ResultActions result, String name) throws Exception {
        var match = Pattern.compile("\"" + name + "\":\"([^\"]+)\"")
                .matcher(result.andReturn().getResponse().getContentAsString());
        match.find();
        return match.group(1);
    }

    private String requestCode() throws Exception {
        post("/auth/password-reset", "{'email':'Reader1@Example.com'}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(300))
                .andExpect(jsonPath("$.resendAfter").value(60));
        var code = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendCode(eq("reader1@example.com"), eq("reader1"), code.capture(), eq(5L));
        return code.getValue();
    }

    private String wrong(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test void resetPasswordWithEmailCodeAndRevokeOldTokens() throws Exception {
        String oldToken = "Bearer " + field(post("/auth/login", "{'username':'reader1','password':'old-pass-123'}"), "token");
        String code = requestCode();

        post("/auth/password-reset/verify", "{'email':'reader1@example.com','code':'" + wrong(code) + "'}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("còn 4 lần")));
        String token = field(post("/auth/password-reset/verify",
                "{'email':'reader1@example.com','code':'" + code + "'}").andExpect(status().isOk()), "resetToken");

        // Mã đã dùng thì không đổi lấy token lần nữa
        post("/auth/password-reset/verify", "{'email':'reader1@example.com','code':'" + code + "'}")
                .andExpect(status().isBadRequest());
        post("/auth/password-reset/confirm", "{'resetToken':'" + token + "','password':'old-pass-123'}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mật khẩu mới phải khác mật khẩu cũ."));
        post("/auth/password-reset/confirm", "{'resetToken':'" + token + "','password':'short'}")
                .andExpect(status().isBadRequest());
        post("/auth/password-reset/confirm", "{'resetToken':'" + token + "','password':'new-pass-456'}")
                .andExpect(status().isNoContent());

        post("/auth/password-reset/confirm", "{'resetToken':'" + token + "','password':'another-pass-789'}")
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/profile").header("Authorization", oldToken)).andExpect(status().isUnauthorized());
        post("/auth/login", "{'username':'reader1','password':'old-pass-123'}").andExpect(status().isUnauthorized());
        post("/auth/login", "{'username':'reader1','password':'new-pass-456'}").andExpect(status().isOk());
    }

    @Test void unknownEmailLooksTheSameAndSendsNothing() throws Exception {
        post("/auth/password-reset", "{'email':'nobody@example.com'}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(300))
                .andExpect(jsonPath("$.resendAfter").value(60));
        post("/auth/password-reset/verify", "{'email':'nobody@example.com','code':'123456'}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(mailer);
    }

    @Test void tooManyWrongCodesLockTheCode() throws Exception {
        String code = requestCode();
        for (int i = 0; i < 5; i++) {
            post("/auth/password-reset/verify", "{'email':'reader1@example.com','code':'" + wrong(code) + "'}")
                    .andExpect(status().isBadRequest());
        }
        post("/auth/password-reset/verify", "{'email':'reader1@example.com','code':'" + code + "'}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("quá nhiều lần")));
    }

    @Test void askingAgainTooSoonDoesNotSendAnotherCode() throws Exception {
        requestCode();
        post("/auth/password-reset", "{'email':'reader1@example.com'}").andExpect(status().isOk());
        verify(mailer, times(1)).sendCode(anyString(), anyString(), anyString(), anyLong());
    }

    @Test void failedResendKeepsThePreviousCodeUsable() throws Exception {
        String code = requestCode();
        // Giả như đã qua 60 giây để được gửi lại
        resets.findAll().forEach(r -> {
            r.setCreatedAt(r.getCreatedAt().minusSeconds(61));
            resets.save(r);
        });
        doThrow(new org.springframework.mail.MailSendException("SMTP chưa kích hoạt"))
                .when(mailer).sendCode(anyString(), anyString(), anyString(), anyLong());

        post("/auth/password-reset", "{'email':'reader1@example.com'}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Không gửi được email xác nhận lúc này. Vui lòng thử lại sau."));
        post("/auth/password-reset/verify", "{'email':'reader1@example.com','code':'" + code + "'}")
                .andExpect(status().isOk());
    }

    @Test void invalidEmailIsRejected() throws Exception {
        post("/auth/password-reset", "{'email':'not-an-email'}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email không hợp lệ."));
    }
}
