package com.yomii_app.backend.api;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.LibraryVisit;
import com.yomii_app.backend.entity.ReadingHistory;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.ChapterRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api/v1/profile/library")
public class LibrarySyncController {
    private static final int LIMIT = 20;
    private final EntityManager entities;
    private final ChapterRepository chapters;

    public LibrarySyncController(EntityManager entities, ChapterRepository chapters) {
        this.entities = entities;
        this.chapters = chapters;
    }

    public record Progress(@NotNull @Positive Long id, @NotNull @Min(0) @Max(100) Integer percent,
                           @PositiveOrZero long readAt) {}
    public record Visit(@NotNull @Positive Long storyId, @Positive long viewedAt) {}
    public record Changes(@Size(max = LIMIT) List<@NotNull @Valid Progress> history,
                          @Size(max = LIMIT) List<@NotNull @Valid Visit> visits) {}
    public record HistoryRow(Long storyId, Long id, Long number, String type, Integer percent,
                             Long readAt, LocalDateTime updatedAt) {}
    public record VisitRow(Long storyId, Long viewedAt) {}
    public record Entry(Long storyId, Long id, Long number, String type, int percent, long readAt) {}
    public record Library(List<Entry> history, List<VisitRow> visits, long visitsClearedAt) {}
    public record StoredProgress(Long id, Long chapterId, Integer percent, Long readAt, LocalDateTime updatedAt) {}

    @GetMapping
    @Transactional(readOnly = true)
    public Library read(Authentication authentication) {
        return snapshot(user(authentication, LockModeType.NONE));
    }

    @PutMapping
    @Transactional
    public Library sync(Authentication authentication, @Valid @RequestBody Changes changes) {
        User user = user(authentication, LockModeType.PESSIMISTIC_WRITE);
        long now = System.currentTimeMillis();
        if (changes.history() != null) {
            for (Progress progress : changes.history()) mergeProgress(user, progress, now);
        }
        if (changes.visits() != null) {
            for (Visit visit : changes.visits()) mergeVisit(user, visit, now);
        }
        return snapshot(user);
    }

    @DeleteMapping("/visits")
    @Transactional
    public Library clearVisits(Authentication authentication) {
        User user = user(authentication, LockModeType.PESSIMISTIC_WRITE);
        user.setVisitsClearedAt(System.currentTimeMillis());
        entities.createQuery("delete from LibraryVisit v where v.user = :user")
                .setParameter("user", user).executeUpdate();
        return snapshot(user);
    }

    private void mergeProgress(User user, Progress progress, long now) {
        // Bỏ qua chương đã ẩn/xóa để một bản lưu cũ không chặn toàn bộ lần đồng bộ.
        Long storyId = chapters.findPublicStoryIdForChapter(progress.id()).orElse(null);
        if (storyId == null) return;
        var matches = entities.createQuery("""
                select h.id, c.id, h.readPercent, h.readAt, h.updateAt
                from ReadingHistory h left join h.chapter c where h.user = :user and h.story.id = :story
                  and h.deletedAt is null order by h.updateAt desc, h.id desc
                """, StoredProgress.class).setParameter("user", user).setParameter("story", storyId)
                .setMaxResults(1).getResultList();
        long incomingAt = Math.min(now, progress.readAt());
        if (matches.isEmpty()) {
            var history = new ReadingHistory();
            history.setUser(user);
            history.setStory(entities.getReference(Story.class, storyId));
            history.setChapter(entities.getReference(Chapter.class, progress.id()));
            history.setReadPercent(progress.percent());
            history.setReadAt(incomingAt);
            entities.persist(history);
            return;
        }

        StoredProgress existing = matches.getFirst();
        boolean sameChapter = progress.id().equals(existing.chapterId());
        long savedAt = timestamp(existing.readAt(), existing.updatedAt());
        if (!sameChapter && (incomingAt == 0 || incomingAt <= savedAt)) return;
        int savedPercent = existing.percent() == null ? 0 : existing.percent();
        int percent = sameChapter ? Math.max(savedPercent, progress.percent()) : progress.percent();
        long readAt = Math.max(savedAt, incomingAt);
        if (sameChapter && percent == savedPercent && readAt == savedAt) return;
        // Cập nhật cột cần thiết mà không nạp LONGTEXT của chương vào lần đồng bộ.
        entities.createQuery("""
                update ReadingHistory h set h.chapter = :chapter, h.readPercent = :percent, h.readAt = :readAt,
                    h.pageNumber = case when :sameChapter = true then h.pageNumber else null end,
                    h.updateAt = :updatedAt where h.id = :id
                """).setParameter("chapter", entities.getReference(Chapter.class, progress.id()))
                .setParameter("percent", percent).setParameter("readAt", readAt)
                .setParameter("sameChapter", sameChapter).setParameter("updatedAt", LocalDateTime.now())
                .setParameter("id", existing.id()).executeUpdate();
    }

    private void mergeVisit(User user, Visit visit, long now) {
        long time = Math.min(now, visit.viewedAt());
        if (time <= cutoff(user)) return;
        var existing = entities.createQuery("""
                select v from LibraryVisit v join v.story s where v.user = :user and s.id = :story
                  and s.deletedAt is null and s.isPublished = true
                """, LibraryVisit.class).setParameter("user", user).setParameter("story", visit.storyId())
                .getResultList();
        if (!existing.isEmpty()) {
            var row = existing.getFirst();
            if (time > row.getViewedAt()) row.setViewedAt(time);
        } else {
            var published = entities.createQuery("""
                    select s.id from Story s where s.id = :id and s.deletedAt is null and s.isPublished = true
                    """, Long.class).setParameter("id", visit.storyId()).getResultList();
            if (!published.isEmpty()) {
                entities.persist(new LibraryVisit(user, entities.getReference(Story.class, visit.storyId()), time));
            }
        }
    }

    private Library snapshot(User user) {
        var history = entities.createQuery("""
                select s.id, c.id, c.chapterNumber, s.type, h.readPercent, h.readAt, h.updateAt
                from ReadingHistory h join h.story s join h.chapter c
                where h.user = :user and h.deletedAt is null and s.deletedAt is null and s.isPublished = true
                  and c.story = s and c.deletedAt is null and c.isPublished = true
                  and not exists (select newer.id from ReadingHistory newer
                      where newer.user = h.user and newer.story = s and newer.deletedAt is null
                        and (newer.updateAt > h.updateAt or (newer.updateAt = h.updateAt and newer.id > h.id)))
                order by coalesce(h.readAt, 0) desc, h.updateAt desc, h.id desc
                """, HistoryRow.class).setParameter("user", user).setMaxResults(LIMIT).getResultList().stream()
                .map(row -> new Entry(row.storyId(), row.id(), row.number(), row.type(),
                        row.percent() == null ? 0 : row.percent(), timestamp(row.readAt(), row.updatedAt())))
                .toList();
        var visits = entities.createQuery("""
                select s.id, v.viewedAt from LibraryVisit v join v.story s
                where v.user = :user and s.deletedAt is null and s.isPublished = true
                order by v.viewedAt desc, v.id desc
                """, VisitRow.class).setParameter("user", user).setMaxResults(LIMIT).getResultList();
        return new Library(history, visits, cutoff(user));
    }

    private User user(Authentication authentication, LockModeType lock) {
        var user = entities.find(User.class, authentication.getName(), lock);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }

    private static long timestamp(Long time, LocalDateTime fallback) {
        if (time != null) return time;
        return fallback == null ? 0 : fallback.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static long cutoff(User user) {
        return user.getVisitsClearedAt() == null ? 0 : user.getVisitsClearedAt();
    }
}
