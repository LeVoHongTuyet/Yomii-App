package com.yomii_app.backend.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ApiErrorDispatchConfig {
    @Bean
    FilterRegistrationBean<Filter> apiErrorDispatchFilter() {
        Filter filter = (request, response, chain) -> {
            var http = (HttpServletRequest) request;
            Object uri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
            Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
            if (!(uri instanceof String path) || !path.startsWith(http.getContextPath() + "/api/")
                    || !(status instanceof Integer code)) {
                chain.doFilter(request, response);
                return;
            }

            // Chỉ dùng thông báo cố định, không đưa exception hoặc stack trace vào JSON.
            String message = switch (code) {
                case 400 -> "Dữ liệu gửi lên không hợp lệ.";
                case 401 -> "Vui lòng đăng nhập lại.";
                case 403 -> "Bạn không có quyền thực hiện thao tác này.";
                case 404 -> "Không tìm thấy đường dẫn.";
                case 405 -> "Phương thức yêu cầu không được hỗ trợ.";
                case 413 -> UploadLimitFilter.MESSAGE;
                case 415 -> "Định dạng gửi lên không được hỗ trợ.";
                default -> code >= 500 ? "Máy chủ gặp lỗi. Vui lòng thử lại sau." : "Yêu cầu không thành công.";
            };
            var result = (HttpServletResponse) response;
            result.setStatus(code);
            result.setContentType(MediaType.APPLICATION_JSON_VALUE);
            result.setCharacterEncoding(StandardCharsets.UTF_8.name());
            result.getWriter().write("{\"message\":\"" + message + "\"}");
        };
        var registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/*");
        registration.setDispatcherTypes(DispatcherType.ERROR);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
