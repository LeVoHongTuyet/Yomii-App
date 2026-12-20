package com.yomii_app.backend;

import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

// Q6 trên Tomcat thật (MockMvc không có giới hạn multipart và cách giải mã của Tomcat):
// gửi quá giới hạn thì quay lại trang kèm câu báo; gửi bình thường thì chữ có dấu vẫn đọc đúng UTF-8.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:upload_limit_server;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false",
        "spring.servlet.multipart.max-request-size=1MB", "spring.servlet.multipart.max-file-size=1MB"
})
class UploadLimitServerTests {
    @Autowired Environment environment;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;

    HttpClient client;
    String base;

    @BeforeEach void setUp() throws Exception {
        if (users.findByUsernameIgnoreCaseAndDeletedAtIsNull("upload-admin").isEmpty()) {
            User admin = new User();
            admin.setUsername("upload-admin");
            admin.setRole("ADMIN");
            admin.setPassword(passwords.encode("upload-password"));
            users.saveAndFlush(admin);
        }
        base = "http://localhost:" + environment.getProperty("local.server.port") + "/yomiiapp";
        client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String token = csrf(get("/admin/login"));
        String form = "username=upload-admin&password=upload-password&_csrf=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        var login = client.send(HttpRequest.newBuilder(URI.create(base + "/admin/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertTrue(login.headers().firstValue("Location").orElse("").contains("/admin/dashboard"), "Đăng nhập admin");
    }

    @Test void vietnameseTextInMultipartFormIsReadAsUtf8() throws Exception {
        String token = csrf(get("/admin/stories"));
        // Thể loại không tồn tại để form báo lỗi, không tạo gì; nếu đọc sai mã thì lỗi sẽ là "Vui lòng chọn trạng thái"
        var response = postMultipart("/admin/stories", List.of(
                new String[]{"_csrf", token}, new String[]{"title", "Truyện thử chữ có dấu"},
                new String[]{"status", "Hoàn thành"}, new String[]{"published", "true"},
                new String[]{"type", "NOVEL"}, new String[]{"hasChapters", "true"},
                new String[]{"categoryIds", "999999"}), 0, null);
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Không tìm thấy thể loại đã chọn"), "Trạng thái “Hoàn thành” phải được nhận đúng");
        assertTrue(response.body().contains("value=\"Truyện thử chữ có dấu\""));
    }

    // Q17: form upload chỉ gửi CSRF token trong body (không còn trên URL) vẫn được Tomcat thật chấp nhận
    @Test void multipartFormsKeepCsrfTokenOutOfTheUrl() throws Exception {
        for (String path : List.of("/admin/stories", "/admin/chapters", "/admin/pages")) {
            assertFalse(get(path).contains("?_csrf="), path);
        }
        var withoutToken = postMultipart("/admin/stories", List.<String[]>of(new String[]{"title", "Không token"}), 0, null);
        assertEquals(403, withoutToken.statusCode(), "Thiếu token vẫn bị chặn");
    }

    @Test void oversizedUploadReturnsToThePageWithMessage() throws Exception {
        String token = csrf(get("/admin/chapters"));
        var response = postMultipart("/admin/chapters", List.of(
                new String[]{"_csrf", token}, new String[]{"title", "Chương"}),
                2 * 1024 * 1024, base + "/admin/chapters?page=0");
        assertEquals(302, response.statusCode());
        String location = response.headers().firstValue("Location").orElseThrow();
        assertTrue(location.endsWith("/yomiiapp/admin/chapters?page=0"), location);
        String page = get(location.replaceFirst("^.*/yomiiapp", ""));
        assertTrue(page.contains("Ảnh gửi lên quá lớn"), "Trang được chuyển tới hiện câu báo");
    }

    private String get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    private static String csrf(String html) {
        Matcher matcher = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(matcher.find(), "Có mã CSRF trên trang");
        return matcher.group(1);
    }

    private HttpResponse<String> postMultipart(String path, List<String[]> fields, int imageBytes, String referer)
            throws Exception {
        String boundary = "----yomii" + System.nanoTime();
        var body = new ByteArrayOutputStream();
        for (String[] field : fields) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field[0] + "\"\r\n\r\n"
                    + field[1] + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        if (imageBytes > 0) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"pageFiles\"; filename=\"a.jpg\"\r\n"
                    + "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(new byte[imageBytes]);
            body.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        if (referer != null) {
            request.header("Referer", referer);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
