package com.yomii_app.backend;

import com.yomii_app.backend.config.UploadLimitFilter;
import jakarta.servlet.http.Part;
import org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException;
import org.apache.tomcat.util.http.fileupload.impl.SizeLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.SessionFlashMapManager;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Q6: gửi ảnh vượt giới hạn thì quay lại trang đang đứng kèm câu báo, không ra trang lỗi 413
class UploadLimitFilterTests {
    private final UploadLimitFilter filter = new UploadLimitFilter();

    // Giả lập Tomcat từ chối khi đọc form multipart
    private static MockHttpServletRequest upload(String path, Exception failure) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/yomiiapp" + path) {
            @Override
            public Collection<Part> getParts() {
                if (failure != null) {
                    throw new IllegalStateException(failure);
                }
                return List.of();
            }
        };
        request.setContextPath("/yomiiapp");
        request.setContentType("multipart/form-data; boundary=x");
        request.setServerName("localhost");
        return request;
    }

    @Test void tooLargeRequestGoesBackToTheSamePageWithMessage() throws Exception {
        var request = upload("/admin/chapters", new SizeLimitExceededException("too big", 120, 110));
        request.addHeader("Referer", "http://localhost:8080/yomiiapp/admin/chapters?storyId=5&page=1");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);

        assertNull(chain.getRequest(), "Không đi tiếp vào Spring Security / controller");
        assertEquals("/yomiiapp/admin/chapters?storyId=5&page=1", response.getRedirectedUrl());
        // Đọc flash đã lưu trong session cho trang được chuyển tới
        @SuppressWarnings("unchecked")
        List<FlashMap> saved = (List<FlashMap>) request.getSession()
                .getAttribute(SessionFlashMapManager.class.getName() + ".FLASH_MAPS");
        assertNotNull(saved);
        assertEquals("/yomiiapp/admin/chapters", saved.get(0).getTargetRequestPath());
        assertTrue(saved.get(0).get("formError").toString().startsWith("Ảnh gửi lên quá lớn"));
    }

    @Test void singleImageOverLimitIsHandledToo() throws Exception {
        var request = upload("/admin/pages", new FileSizeLimitExceededException("file too big", 6, 5));
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals("/yomiiapp/admin/pages", response.getRedirectedUrl(), "Không có Referer thì về danh sách tương ứng");
    }

    @Test void foreignRefererIsIgnored() throws Exception {
        var request = upload("/admin/stories", new SizeLimitExceededException("too big", 120, 110));
        request.addHeader("Referer", "http://evil.example/yomiiapp/admin/users");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals("/yomiiapp/admin/stories", response.getRedirectedUrl());
    }

    @Test void apiGetsJsonMessage() throws Exception {
        var request = upload("/api/v1/me/avatar", new FileSizeLimitExceededException("file too big", 6, 5));
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals(413, response.getStatus());
        assertTrue(response.getContentAsString().contains("Ảnh gửi lên quá lớn"));
    }

    @Test void normalUploadPassesThrough() throws Exception {
        var request = upload("/admin/chapters", null);
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertSame(request, chain.getRequest());
    }

    @Test void otherErrorsAreNotSwallowed() {
        var request = upload("/admin/chapters", new java.io.IOException("broken stream"));
        assertThrows(IllegalStateException.class,
                () -> filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain()));
    }
}
