package com.yomii_app.backend.ai;

import com.yomii_app.backend.api.ReadingApiController;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// Trợ lý AI cho người đọc (cần đăng nhập): AI1 tóm tắt, AI2 hỏi đáp, AI3 tìm truyện, AI4 giải nghĩa, AI5 nhân vật
@RestController
public class AiController {
    private final ReaderAiService reader;
    private final StoryFinderService finder;

    public AiController(ReaderAiService reader, StoryFinderService finder) {
        this.reader = reader;
        this.finder = finder;
    }

    public record Question(@NotBlank String question) {}
    public record Term(String term, String context) {}
    public record Search(String query) {}

    @GetMapping("/api/v1/profile/recap/{chapterId}")
    public ReaderAiService.Recap recap(Authentication authentication, @PathVariable Long chapterId) {
        return reader.recap(viewer(authentication), chapterId);
    }

    @PostMapping("/api/v1/ai/chapters/{chapterId}/ask")
    public ReaderAiService.Answer ask(Authentication authentication, @PathVariable Long chapterId, @RequestBody Question body) {
        return reader.ask(viewer(authentication), chapterId, body.question());
    }

    @GetMapping("/api/v1/ai/chapters/{chapterId}/characters")
    public ReaderAiService.Characters characters(Authentication authentication, @PathVariable Long chapterId) {
        return reader.characters(viewer(authentication), chapterId);
    }

    @PostMapping("/api/v1/ai/chapters/{chapterId}/explain")
    public ReaderAiService.Explanation explain(Authentication authentication, @PathVariable Long chapterId, @RequestBody Term body) {
        return reader.explain(viewer(authentication), chapterId, body.term(), body.context());
    }

    @PostMapping("/api/v1/ai/stories/find")
    public StoryFinderService.Result find(Authentication authentication, @RequestBody Search body) {
        return finder.find(viewer(authentication), body.query());
    }

    private static String viewer(Authentication authentication) {
        String viewer = ReadingApiController.viewer(authentication);
        if (viewer == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        return viewer;
    }
}
