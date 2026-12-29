package com.yomii_app.backend.contest;

import com.yomii_app.backend.api.ReadingApiController;
import com.yomii_app.backend.api.ReadingApiService;
import com.yomii_app.backend.contest.ContestService.*;
import com.yomii_app.backend.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// Cuộc thi viết trên app: xem, bình chọn; tác giả gửi và rút truyện dự thi
@RestController
@RequestMapping("/api/v1")
public class ContestApiController {
    private final ContestService contests;
    private final ReadingApiService reading;
    private final EntityManager entities;

    public ContestApiController(ContestService contests, ReadingApiService reading, EntityManager entities) {
        this.contests = contests;
        this.reading = reading;
        this.entities = entities;
    }

    public record VoteForm(Long entryId) {}
    public record EntryForm(Long storyId) {}

    @GetMapping("/contests")
    public List<Card> list() {
        return contests.list();
    }

    @GetMapping("/contests/{id}")
    public Detail detail(Authentication auth, @PathVariable Long id) {
        return abs(contests.detail(id, ReadingApiController.viewer(auth)));
    }

    @PutMapping("/contests/{id}/vote")
    public Detail vote(Authentication auth, @PathVariable Long id, @RequestBody(required = false) VoteForm form) {
        return abs(contests.vote(user(auth), id, form == null ? null : form.entryId()));
    }

    @DeleteMapping("/contests/{id}/vote")
    public Detail unvote(Authentication auth, @PathVariable Long id) {
        return abs(contests.unvote(user(auth), id));
    }

    @GetMapping("/writer/contests/{id}/stories")
    public List<Eligible> eligible(Authentication auth, @PathVariable Long id) {
        return contests.eligible(user(auth), id).stream()
                .map(e -> new Eligible(e.storyId(), e.title(), reading.absoluteUrl(e.coverImage()), e.entered(), e.problem())).toList();
    }

    @PostMapping("/writer/contests/{id}/entries")
    public Detail enter(Authentication auth, @PathVariable Long id, @RequestBody(required = false) EntryForm form) {
        return abs(contests.enter(user(auth), id, form == null ? null : form.storyId()));
    }

    @DeleteMapping("/writer/contest-entries/{id}")
    public Detail withdraw(Authentication auth, @PathVariable Long id) {
        return abs(contests.withdraw(user(auth), id));
    }

    private Detail abs(Detail d) {
        return new Detail(d.contest(), d.description(), d.entries().stream().map(e -> new Entry(e.id(), e.storyId(), e.title(),
                reading.absoluteUrl(e.coverImage()), e.type(), e.author(), e.authorUsername(), e.votes(), e.place(), e.mine())).toList(),
                d.myVote(), d.canVote(), d.canEnter());
    }

    private User user(Authentication auth) {
        String viewer = ReadingApiController.viewer(auth);
        User user = viewer == null ? null : entities.find(User.class, viewer);
        if (user == null || user.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        return user;
    }
}
