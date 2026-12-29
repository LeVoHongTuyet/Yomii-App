package com.yomii_app.backend;

import com.yomii_app.backend.auth.GoogleTokenVerifier;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Đăng nhập Google: tạo tài khoản mới, gắn vào tài khoản cùng email, tài khoản không mật khẩu
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:googlelogin;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "app.upload-dir=target/test-uploads",
        "app.mail.brevo-api-key="
})
@Transactional
class GoogleLoginTests {
    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @MockitoBean GoogleTokenVerifier google;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(google.enabled()).thenReturn(true);
    }

    static String json(String text) {
        return text.replace('\'', '"');
    }

    String googleLogin(String token) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'idToken':'" + token + "'}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(body);
        assertTrue(m.find(), body);
        return "Bearer " + m.group(1);
    }

    @Test
    void createsAccountThenReusesIt() throws Exception {
        when(google.verify("tok-1")).thenReturn(new GoogleTokenVerifier.Identity("sub-1", "lan.anh@gmail.com", "Anh", "Lan", null));
        String token = googleLogin("tok-1");
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.username").value("lan_anh")).andExpect(jsonPath("$.email").value("lan.anh@gmail.com"))
                .andExpect(jsonPath("$.hasPassword").value(false)).andExpect(jsonPath("$.google").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true)).andExpect(jsonPath("$.firstName").value("Anh"));
        googleLogin("tok-1");
        assertEquals(1L, entities.createQuery("select count(u) from User u where u.googleId = 'sub-1'", Long.class).getSingleResult());

        // Đặt mật khẩu lần đầu không cần mật khẩu cũ, sau đó đăng nhập thường được
        mvc.perform(put("/api/v1/profile/password").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'newPassword':'brand-new-pass'}")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'lan_anh','password':'brand-new-pass'}")))
                .andExpect(status().isOk());
    }

    @Test
    void linksExistingEmailAndHandlesConflicts() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'username':'has_pass','email':'same@example.com','password':'example-pass-1'}")))
                .andExpect(status().isCreated());
        when(google.verify("tok-2")).thenReturn(new GoogleTokenVerifier.Identity("sub-2", "same@example.com", null, null, null));
        String token = googleLogin("tok-2");
        mvc.perform(get("/api/v1/profile").header("Authorization", token))
                .andExpect(jsonPath("$.username").value("has_pass")).andExpect(jsonPath("$.hasPassword").value(true))
                .andExpect(jsonPath("$.emailVerified").value(true));

        // Tên đăng nhập trùng thì thêm số
        when(google.verify("tok-3")).thenReturn(new GoogleTokenVerifier.Identity("sub-3", "has.pass@other.com", null, null, null));
        String other = googleLogin("tok-3");
        mvc.perform(get("/api/v1/profile").header("Authorization", other))
                .andExpect(jsonPath("$.username", matchesPattern("has_pass\\d{4}")));

        // Token sai, chưa cấu hình
        when(google.verify("bad")).thenThrow(new GoogleTokenVerifier.InvalidToken("Token Google không hợp lệ."));
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(json("{'idToken':'bad'}")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Token Google không hợp lệ."));
        when(google.enabled()).thenReturn(false);
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(json("{'idToken':'tok-1'}")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void passwordlessAccountDeletesByTypingUsername() throws Exception {
        when(google.verify("tok-4")).thenReturn(new GoogleTokenVerifier.Identity("sub-4", "bye@gmail.com", null, null, null));
        String token = googleLogin("tok-4");
        mvc.perform(delete("/api/v1/profile").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'password':'nope'}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("Tên đăng nhập")));
        mvc.perform(delete("/api/v1/profile").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'password':'BYE'}")))
                .andExpect(status().isNoContent());
        // Tài khoản đã xóa không đăng nhập Google lại được
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(json("{'idToken':'tok-4'}")))
                .andExpect(status().isForbidden());
        User gone = entities.createQuery("select u from User u where u.googleId = 'sub-4'", User.class).getSingleResult();
        assertNotNull(gone.getDeletedAt());
    }
}
