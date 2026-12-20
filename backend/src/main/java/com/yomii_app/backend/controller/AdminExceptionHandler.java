package com.yomii_app.backend.controller;

import com.yomii_app.backend.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;
import java.util.regex.Pattern;

@ControllerAdvice(assignableTypes = {StoryController.class, ChapterController.class,
        ChapterPageController.class, UserController.class, CategoryController.class})
public class AdminExceptionHandler {
    private static final Pattern ADMIN_ACTION = Pattern.compile(
            "/admin/(stories|chapters|pages|users|categories)/[^/]+/(delete|restore|force|move)");

    @ExceptionHandler(ResourceNotFoundException.class)
    public Object notFound(ResourceNotFoundException exception, HttpServletRequest request,
                           RedirectAttributes redirectAttributes) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        var action = ADMIN_ACTION.matcher(path);
        if ("POST".equals(request.getMethod()) && action.matches()) {
            String destination = "/admin/" + action.group(1);
            if ("restore".equals(action.group(2)) || "force".equals(action.group(2))) {
                destination += "-trash";
            }
            redirectAttributes.addFlashAttribute("formError", exception.getMessage());
            return new ModelAndView("redirect:" + destination);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", exception.getMessage()));
    }
}
