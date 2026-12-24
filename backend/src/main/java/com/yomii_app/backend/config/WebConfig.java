package com.yomii_app.backend.config;

import com.yomii_app.backend.service.FileUploadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    @Autowired
    private FileUploadService fileUploadService;

    // Lát cắt test web (WebMvcTest) không có bean này nên để tùy chọn
    @Autowired
    private org.springframework.beans.factory.ObjectProvider<com.yomii_app.backend.audit.AdminAuditInterceptor> auditInterceptor;

    // Nhật ký thao tác trong trang quản trị (GA6)
    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        auditInterceptor.ifAvailable(interceptor -> registry.addInterceptor(interceptor).addPathPatterns("/admin/**"));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = fileUploadService.getUploadDirectory().toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }
}
