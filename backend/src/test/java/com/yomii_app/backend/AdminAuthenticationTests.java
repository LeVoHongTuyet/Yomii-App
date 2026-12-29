package com.yomii_app.backend;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import com.yomii_app.backend.service.UserService;
import com.yomii_app.backend.dto.request.UserUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin_auth;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class AdminAuthenticationTests {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired UserService userService;
    MockMvc mvc;

    @BeforeEach void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        User admin = new User(); admin.setUsername("test-admin");
        admin.setRole("ADMIN"); admin.setPassword(passwords.encode("correct-password"));
        users.saveAndFlush(admin);
    }

    @Test void anonymousRequestsAndLegacyDataEndpointsAreProtected() throws Exception {
        for (String path : new String[]{"/admin", "/admin/stories", "/users/123", "/story/123", "/chapter/123", "/chapterPage/123", "/category/123"}) {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/admin/login"));
        }
        mvc.perform(get("/yomiiapp/admin/login").contextPath("/yomiiapp"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/yomiiapp/admin/login")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test void loginCreatesSessionAndLogoutInvalidatesIt() throws Exception {
        var result = mvc.perform(post("/yomiiapp/admin/login").contextPath("/yomiiapp").with(csrf())
                        .param("username", "TEST-ADMIN").param("password", "correct-password"))
                .andExpect(redirectedUrl("/yomiiapp/admin/dashboard")).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        mvc.perform(get("/admin/dashboard").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đăng xuất")));
        mvc.perform(get("/admin/login").session(session)).andExpect(redirectedUrl("/admin/dashboard"));
        mvc.perform(post("/admin/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/logout").session(session).with(csrf()))
                .andExpect(redirectedUrl("/admin/login?logout"));
        assertTrue(session.isInvalid());
        mvc.perform(get("/admin/dashboard")).andExpect(status().is3xxRedirection());
    }

    @Test void wrongPasswordDeletedAndNonAdminAccountsCannotLogin() throws Exception {
        mvc.perform(post("/admin/login").with(csrf()).param("username", "test-admin").param("password", "wrong"))
                .andExpect(redirectedUrl("/admin/login?error"));
        User reader = new User(); reader.setUsername("reader"); reader.setPassword(passwords.encode("reader-password"));
        users.saveAndFlush(reader);
        mvc.perform(post("/admin/login").with(csrf()).param("username", "reader").param("password", "reader-password"))
                .andExpect(redirectedUrl("/admin/login?error"));
        User admin = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("test-admin").orElseThrow();
        admin.setDeletedAt(LocalDateTime.now()); users.saveAndFlush(admin);
        mvc.perform(post("/admin/login").with(csrf()).param("username", "test-admin").param("password", "correct-password"))
                .andExpect(redirectedUrl("/admin/login?error"));
        mvc.perform(get("/admin/dashboard").with(user("reader").roles("USER"))).andExpect(status().isForbidden());
    }

    // Backend khởi động lại thì phiên mất, nhưng cookie ghi nhớ vẫn đăng nhập lại được
    @Test void rememberMeCookieSurvivesLostSession() throws Exception {
        var login = mvc.perform(post("/admin/login").with(csrf()).param("username", "test-admin")
                        .param("password", "correct-password").param("remember", "on"))
                .andExpect(redirectedUrl("/admin/dashboard")).andReturn();
        jakarta.servlet.http.Cookie remember = login.getResponse().getCookie("YOMII_ADMIN_REMEMBER");
        assertNotNull(remember);
        assertTrue(remember.isHttpOnly());
        mvc.perform(get("/admin/dashboard").cookie(remember)).andExpect(status().isOk());
        // Không tick ghi nhớ thì không có cookie
        var plain = mvc.perform(post("/admin/login").with(csrf()).param("username", "test-admin")
                .param("password", "correct-password")).andReturn();
        assertNull(plain.getResponse().getCookie("YOMII_ADMIN_REMEMBER"));
        // Tài khoản bị khóa thì cookie hết tác dụng
        User admin = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("test-admin").orElseThrow();
        admin.setLockedUntil(LocalDateTime.now().plusDays(1)); users.saveAndFlush(admin);
        mvc.perform(get("/admin/dashboard").cookie(remember)).andExpect(status().is3xxRedirection());
    }

    @Test void adminFormsContainCsrfIncludingMultipartUploads() throws Exception {
        for (String path : new String[]{"/admin/stories", "/admin/pages", "/admin/users", "/admin/categories"}) {
            mvc.perform(get(path).with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"_csrf\"")));
        }
        mvc.perform(post("/admin/categories").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        var page = mvc.perform(get("/admin/pages").with(user("admin").roles("ADMIN")))
                .andReturn();
        String html = page.getResponse().getContentAsString();
        // Q17: token nằm trong body (ô ẩn), không lộ trên URL
        assertFalse(html.contains("?_csrf="), "CSRF token must not be in form URLs");
        var token = java.util.regex.Pattern.compile("id=\"createPagesForm\"[^>]*>\\s*<input type=\"hidden\" name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertTrue(token.find(), "Multipart form must carry CSRF token in a hidden field");
        mvc.perform(multipart("/admin/pages").param("_csrf", token.group(1))
                        .session((MockHttpSession) page.getRequest().getSession(false))
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test void changedPasswordIsEncodedAndUsableForLogin() throws Exception {
        User admin = users.findByUsernameIgnoreCaseAndDeletedAtIsNull("test-admin").orElseThrow();
        var request = new UserUpdateRequest(); request.setPassword("new-password");
        userService.updateUser(admin.getId(), request);
        assertTrue(passwords.matches("new-password", admin.getPassword()));
        mvc.perform(post("/admin/login").with(csrf()).param("username", "test-admin").param("password", "new-password"))
                .andExpect(redirectedUrl("/admin/dashboard"));
    }
}
