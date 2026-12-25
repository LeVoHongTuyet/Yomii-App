package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// C2: sai mật khẩu nhiều lần thì bị chặn một lúc, cả app lẫn trang quản trị
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:login_throttle;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
class LoginThrottleTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired LoginThrottle throttle;

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private void account(String username, String role) {
        if (users.findByUsernameIgnoreCaseAndDeletedAtIsNull(username).isPresent()) return;
        User user = new User();
        user.setUsername(username);
        user.setRole(role);
        user.setPassword(passwords.encode("right-password"));
        users.saveAndFlush(user);
    }

    private String body(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    @Test
    void appLoginBlocksAfterFiveWrongPasswordsEvenForTheRightOne() throws Exception {
        account("guesser", "USER");
        MockMvc mvc = mvc();
        for (int i = 1; i < LoginThrottle.MAX_FAILURES; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("guesser", "nope" + i)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("GUESSER", "nope")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message", containsString("thử lại sau 15 phút")));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("guesser", "right-password")))
                .andExpect(status().isTooManyRequests());
        // Tài khoản khác không bị ảnh hưởng
        account("bystander", "USER");
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("bystander", "right-password")))
                .andExpect(status().isOk());
        throttle.succeeded("guesser");
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("guesser", "right-password")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
    }

    @Test
    void successfulLoginResetsTheCount() throws Exception {
        account("forgetful", "USER");
        MockMvc mvc = mvc();
        for (int round = 0; round < 3; round++) {
            for (int i = 1; i < LoginThrottle.MAX_FAILURES; i++) {
                mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("forgetful", "nope")))
                        .andExpect(status().isUnauthorized());
            }
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body("forgetful", "right-password")))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void adminLoginShowsBlockedMessage() throws Exception {
        account("staff-guess", "ADMIN");
        MockMvc mvc = mvc();
        for (int i = 1; i < LoginThrottle.MAX_FAILURES; i++) {
            mvc.perform(post("/admin/login").with(csrf()).param("username", "staff-guess").param("password", "nope"))
                    .andExpect(redirectedUrl("/admin/login?error"));
        }
        mvc.perform(post("/admin/login").with(csrf()).param("username", "staff-guess").param("password", "nope"))
                .andExpect(redirectedUrl("/admin/login?blocked"));
        mvc.perform(post("/admin/login").with(csrf()).param("username", "staff-guess").param("password", "right-password"))
                .andExpect(redirectedUrl("/admin/login?blocked"));
        mvc.perform(get("/admin/login").param("blocked", ""))
                .andExpect(content().string(containsString("nhập sai quá nhiều lần")));
        throttle.succeeded("staff-guess");
        mvc.perform(post("/admin/login").with(csrf()).param("username", "staff-guess").param("password", "right-password"))
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    @Test
    void blockExpiresAfterFifteenMinutes() {
        LoginThrottle local = new LoginThrottle();
        Instant start = Instant.parse("2026-12-25T10:00:00Z");
        local.setClock(Clock.fixed(start, ZoneOffset.UTC));
        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) local.failed("someone");
        assertEquals(15, local.blockedMinutes("someone"));
        local.setClock(Clock.fixed(start.plus(Duration.ofMinutes(14)), ZoneOffset.UTC));
        assertEquals(1, local.blockedMinutes("someone"));
        local.setClock(Clock.fixed(start.plus(Duration.ofMinutes(15)), ZoneOffset.UTC));
        assertEquals(0, local.blockedMinutes("someone"));
        // Hết chặn thì đếm lại từ đầu: một lần sai nữa chưa bị chặn
        local.failed("someone");
        assertEquals(0, local.blockedMinutes("someone"));
        // Sai rải rác quá 15 phút không cộng dồn
        LoginThrottle slow = new LoginThrottle();
        for (int i = 0; i < 10; i++) {
            slow.setClock(Clock.fixed(start.plus(Duration.ofMinutes(16L * i)), ZoneOffset.UTC));
            slow.failed("slow");
        }
        assertEquals(0, slow.blockedMinutes("slow"));
    }
}
