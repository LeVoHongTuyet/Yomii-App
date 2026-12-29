package com.yomii_app.backend.config;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, com.yomii_app.backend.service.LoginThrottle throttle,
                                            com.yomii_app.backend.service.AuthService users,
                                            @Value("${app.jwt.secret}") String secret) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/admin/login", "/admin.css", "/js/**", "/favicon.ico", "/error").permitAll()
                        .requestMatchers("/admin/denied").authenticated()
                        // App di động tải ảnh bìa và ảnh trang truyện
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/uploads/**").permitAll()
                        // Trang chia sẻ truyện công khai (GM8)
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/s/*", "/l/*").permitAll()
                        // VNPay đưa trình duyệt người nạp xu quay về (TT2)
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/payment/vnpay-return").permitAll()
                        // Phân quyền (GA7): biên tập viên lo truyện, chương, banner; kiểm duyệt viên lo bình luận, báo cáo.
                        // Mọi nhân sự xem được Dashboard và Thống kê; phần còn lại chỉ quản trị viên.
                        .requestMatchers("/admin", "/admin/", "/admin/dashboard*", "/admin/stats*")
                        .hasAnyRole("ADMIN", "EDITOR", "MODERATOR")
                        .requestMatchers("/admin/stories*", "/admin/stories/**", "/admin/chapters*", "/admin/chapters/**",
                                "/admin/pages*", "/admin/pages/**", "/admin/categories*", "/admin/categories/**",
                                "/admin/banners*", "/admin/banners/**", "/admin/export/stories*", "/admin/ai/content/**", "/admin/writers", "/admin/writers/**",
                                "/story/*", "/chapter/*", "/chapterPage/*", "/category/*")
                        .hasAnyRole("ADMIN", "EDITOR")
                        .requestMatchers("/admin/comments*", "/admin/comments/**", "/admin/reports*", "/admin/reports/**",
                                "/admin/banned-words*", "/admin/banned-words/**", "/admin/ai/reports/**",
                                "/comment/*")
                        .hasAnyRole("ADMIN", "MODERATOR")
                        .anyRequest().hasRole("ADMIN"))
                .exceptionHandling(ex -> ex.accessDeniedPage("/admin/denied"))
                .formLogin(form -> form.loginPage("/admin/login")
                        .loginProcessingUrl("/admin/login")
                        .successHandler((request, response, authentication) -> {
                            throttle.succeeded(authentication.getName());
                            response.sendRedirect(request.getContextPath() + "/admin/dashboard");
                        })
                        // C2: đếm lần sai; bị chặn thì báo riêng
                        .failureHandler((request, response, exception) -> {
                            String username = request.getParameter("username");
                            if (exception instanceof org.springframework.security.authentication.BadCredentialsException) {
                                throttle.failed(username);
                            }
                            boolean blocked = throttle.blockedMinutes(username) > 0;
                            response.sendRedirect(request.getContextPath() + "/admin/login?" + (blocked ? "blocked" : "error"));
                        }).permitAll())
                // Ghi nhớ đăng nhập: cookie ký bằng khóa cố định nên backend khởi động lại (devtools, cập nhật)
                // vẫn còn đăng nhập. Đổi mật khẩu, khóa tài khoản hoặc đăng xuất là cookie hết hiệu lực.
                .rememberMe(remember -> remember.key("yomii-admin-remember:" + secret)
                        .userDetailsService(users)
                        .rememberMeParameter("remember")
                        .rememberMeCookieName("YOMII_ADMIN_REMEMBER")
                        .tokenValiditySeconds(7 * 24 * 3600)
                        .useSecureCookie(false))
                .logout(logout -> logout.logoutUrl("/admin/logout")
                        .logoutSuccessUrl("/admin/login?logout")
                        .invalidateHttpSession(true).clearAuthentication(true)
                        .deleteCookies("JSESSIONID", "YOMII_ADMIN_REMEMBER"))
                .build();
    }
}
