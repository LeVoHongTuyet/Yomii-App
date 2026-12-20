package com.yomii_app.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.SessionFlashMapManager;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

// Q6: ảnh gửi lên vượt giới hạn (mỗi ảnh 5 MB, mỗi lần 110 MB) làm Tomcat từ chối ngay khi Spring Security
// đọc ô _csrf, nên controller không kịp báo lỗi và người dùng thấy trang lỗi 413.
// Filter này chạy trước Spring Security, đọc form multipart sớm; nếu quá giới hạn thì quay lại trang
// đang đứng kèm thông báo (trang admin) hoặc trả JSON có câu báo (API).
@Component
// Chạy sau CharacterEncodingFilter (HIGHEST_PRECEDENCE) để chữ có dấu trong form được đọc bằng UTF-8,
// và trước Spring Security (-100)
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class UploadLimitFilter extends OncePerRequestFilter {
    static final String MESSAGE = "Ảnh gửi lên quá lớn: mỗi ảnh tối đa 5 MB và tổng mỗi lần tối đa 100 MB. "
            + "Hãy chia ảnh thành nhiều lần tải.";

    private final SessionFlashMapManager flashMaps = new SessionFlashMapManager();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String type = request.getContentType();
        return !"POST".equals(request.getMethod()) || type == null
                || !type.toLowerCase().startsWith(MediaType.MULTIPART_FORM_DATA_VALUE);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getCharacterEncoding() == null) {
            request.setCharacterEncoding(StandardCharsets.UTF_8.name());
        }
        try {
            request.getParts();
        } catch (IllegalStateException | ServletException | IOException exception) {
            if (!isSizeLimit(exception)) {
                throw exception;
            }
            reject(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isSizeLimit(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            String name = cause.getClass().getSimpleName();
            if (name.equals("SizeLimitExceededException") || name.equals("FileSizeLimitExceededException")
                    || name.equals("MaxUploadSizeExceededException")) {
                return true;
            }
        }
        return false;
    }

    private void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith("/admin/")) {
            response.setStatus(413);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"message\":\"" + MESSAGE + "\"}");
            return;
        }
        String target = backTo(request, path);
        FlashMap flash = new FlashMap();
        flash.put("formError", MESSAGE);
        flash.setTargetRequestPath(request.getContextPath() + target.replaceFirst("\\?.*$", ""));
        flashMaps.saveOutputFlashMap(flash, request, response);
        response.sendRedirect(request.getContextPath() + target);
    }

    // Quay lại trang admin đang đứng (chỉ trang của chính app), không có thì về danh sách tương ứng
    private static String backTo(HttpServletRequest request, String path) {
        String referer = request.getHeader("Referer");
        if (referer != null) {
            try {
                URI uri = URI.create(referer);
                boolean sameHost = uri.getHost() == null || uri.getHost().equalsIgnoreCase(request.getServerName());
                String prefix = request.getContextPath() + "/admin/";
                if (sameHost && uri.getRawPath() != null && uri.getRawPath().startsWith(prefix)) {
                    String back = uri.getRawPath().substring(request.getContextPath().length());
                    return uri.getRawQuery() == null ? back : back + "?" + uri.getRawQuery();
                }
            } catch (IllegalArgumentException ignored) {
                // Referer hỏng thì về danh sách mặc định
            }
        }
        return path.startsWith("/admin/pages") ? "/admin/pages"
                : path.startsWith("/admin/stories") ? "/admin/stories"
                : path.startsWith("/admin/chapters") ? "/admin/chapters" : "/admin/dashboard";
    }
}
