package com.yomii_app.backend.api;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.List;

// /api/** dùng token, không dùng phiên đăng nhập của trang quản trị
@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ApiSecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, TokenService tokens,
            @Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> routes) throws Exception {
        AuthenticationEntryPoint unauthorized = (request, response, exception) ->
                error(response, 401, "Vui lòng đăng nhập lại.");

        AuthenticationEntryPoint missingCredentials = (request, response, exception) -> {
            // Chỉ tra route để chọn mã lỗi. Không gọi handler khi yêu cầu chưa được xác thực.
            if (!ServletRequestPathUtils.hasParsedRequestPath(request)) {
                ServletRequestPathUtils.parseAndCache(request);
            }
            try {
                if (routes.getObject().getHandler(request) == null) {
                    error(response, 404, "Không tìm thấy đường dẫn.");
                    return;
                }
            } catch (HttpRequestMethodNotSupportedException e) {
                String allowed = e.getHeaders().getFirst(HttpHeaders.ALLOW);
                if (allowed != null) response.setHeader(HttpHeaders.ALLOW, allowed);
                error(response, 405, "Phương thức yêu cầu không được hỗ trợ.");
                return;
            } catch (Exception e) {
                // Route có thật nhưng input sai vẫn phải qua xác thực.
                if (!(e instanceof org.springframework.web.ErrorResponse)) {
                    throw new ServletException("Không thể kiểm tra đường dẫn API.", e);
                }
            }
            unauthorized.commence(request, response, exception);
        };
        return http
                .securityMatcher("/api/**")
                // Cho bản web của app (Expo chạy ở localhost:8081...) gọi được API
                .cors(cors -> cors.configurationSource(apiCors()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/password-reset", "/api/v1/auth/password-reset/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/categories", "/api/v1/coin-packages", "/api/v1/stories",
                                "/api/v1/stories/**", "/api/v1/chapters/**", "/api/v1/comments/*/replies").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .authenticationEntryPoint(unauthorized)
                        .jwt(jwt -> jwt.decoder(tokens.decoder()).jwtAuthenticationConverter(tokens)))
                .exceptionHandling(errors -> errors.authenticationEntryPoint(missingCredentials))
                .build();
    }

    private static void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }

    // Token gửi qua header Authorization, không dùng cookie, nên không cần allowCredentials
    private UrlBasedCorsConfigurationSource apiCors() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:[*]", "http://127.0.0.1:[*]",
                "http://192.168.*.*:[*]", "http://172.*.*.*:[*]", "http://10.*.*.*:[*]"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
