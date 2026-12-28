package com.yomii_app.backend.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CommentApiController {
    private final CommentApiService comments;

    public CommentApiController(CommentApiService comments) {
        this.comments = comments;
    }

    public record NewComment(
            @NotBlank(message = "Vui lòng nhập nội dung bình luận.")
            @Size(max = 255, message = "Bình luận tối đa 255 ký tự.") String content,
            Long parentId) {}

    public record NewReport(@Size(max = 255, message = "Lý do tối đa 255 ký tự.") String reason) {}

    // sort: all (mặc định, theo thứ tự đăng), top (nhiều lượt thích), new (mới nhất)
    @GetMapping("/stories/{id}/comments")
    public CommentApiService.CommentPage list(Authentication authentication, @PathVariable Long id,
                                              @RequestParam(defaultValue = "all") String sort,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return comments.list(id, sort, page, size, viewer(authentication));
    }

    @PostMapping("/stories/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentApiService.CommentView create(Authentication authentication, @PathVariable Long id,
                                                @Valid @RequestBody NewComment request) {
        return comments.create(id, request.content(), request.parentId(), authentication.getName());
    }

    @GetMapping("/comments/{id}/replies")
    public List<CommentApiService.CommentView> replies(Authentication authentication, @PathVariable Long id) {
        return comments.replies(id, viewer(authentication));
    }

    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @PathVariable Long id) {
        comments.delete(id, authentication.getName());
    }

    @PutMapping("/comments/{id}/like")
    public CommentApiService.LikeResult like(Authentication authentication, @PathVariable Long id,
                                             @RequestParam boolean enabled) {
        return comments.like(id, authentication.getName(), enabled);
    }

    @PostMapping("/comments/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void report(Authentication authentication, @PathVariable Long id,
                       @Valid @RequestBody(required = false) NewReport request) {
        comments.report(id, authentication.getName(), request == null ? null : request.reason());
    }

    // Người xem chưa đăng nhập vẫn đọc được bình luận, chỉ không biết mình đã thích bình luận nào
    private static String viewer(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) return null;
        return authentication.getName();
    }
}
