package com.yomii_app.backend.api;

import com.yomii_app.backend.community.AuthorService;
import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.entity.BookmarkSync;
import com.yomii_app.backend.entity.ReadMark;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.payment.CheckInService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

// GM17 đồng bộ dấu trang và chương đã đọc, GM18 trang tác giả, GM19 thống kê đọc và huy hiệu
@RestController
@RequestMapping("/api/v1")
public class ReaderSyncController {
    static final int MAX_ITEMS = 500;

    private final EntityManager entities;
    private final ReadingApiService reading;
    private final AuthorService authors;

    public ReaderSyncController(EntityManager entities, ReadingApiService reading, AuthorService authors) {
        this.entities = entities;
        this.reading = reading;
        this.authors = authors;
    }

    // ---------- GM17: dấu trang ----------
    public record BookmarkItem(Long storyId, Long chapterId, boolean marked, String note, String storyTitle,
                               String chapterLabel, long changedAt) {}
    public record BookmarkChanges(List<BookmarkItem> items) {}

    // Gửi các thay đổi trên máy (có thể rỗng), nhận lại mọi dấu trang trên máy chủ. Bản có changedAt lớn hơn thì thắng.
    @PutMapping("/profile/bookmarks")
    @Transactional
    public List<BookmarkItem> syncBookmarks(Authentication authentication, @RequestBody(required = false) BookmarkChanges body) {
        User user = lockedUser(authentication);
        List<BookmarkItem> items = body == null || body.items() == null ? List.of() : body.items();
        if (items.size() > MAX_ITEMS) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tối đa " + MAX_ITEMS + " dấu trang mỗi lần.");
        Map<Long, BookmarkSync> stored = new HashMap<>();
        for (BookmarkSync row : rows(user.getId())) stored.put(row.getChapterId(), row);
        for (BookmarkItem item : items) {
            if (item == null || item.storyId() == null || item.chapterId() == null) continue;
            BookmarkSync row = stored.get(item.chapterId());
            if (row != null && row.getChangedAt() != null && row.getChangedAt() >= item.changedAt()) continue;
            if (row == null) {
                row = new BookmarkSync();
                row.setUserId(user.getId());
                row.setChapterId(item.chapterId());
                stored.put(item.chapterId(), row);
            }
            row.setStoryId(item.storyId());
            row.setMarked(item.marked());
            row.setNote(item.marked() ? cut(item.note(), 255) : null);
            row.setStoryTitle(cut(item.storyTitle(), 200));
            row.setChapterLabel(cut(item.chapterLabel(), 200));
            row.setChangedAt(item.changedAt());
            if (row.getId() == null) entities.persist(row);
        }
        return stored.values().stream()
                .sorted(Comparator.comparing(BookmarkSync::getChangedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(1000)
                .map(r -> new BookmarkItem(r.getStoryId(), r.getChapterId(), Boolean.TRUE.equals(r.getMarked()), r.getNote(),
                        r.getStoryTitle(), r.getChapterLabel(), r.getChangedAt() == null ? 0 : r.getChangedAt()))
                .toList();
    }

    private List<BookmarkSync> rows(String userId) {
        return entities.createQuery("select b from BookmarkSync b where b.userId = :user", BookmarkSync.class)
                .setParameter("user", userId).getResultList();
    }

    private static String cut(String text, int max) {
        if (text == null) return null;
        String value = text.strip();
        return value.length() > max ? value.substring(0, max) : value;
    }

    // ---------- GM17: chương đã đọc ----------
    public record ReadMarks(Long storyId, List<Long> chapterIds) {}

    @GetMapping("/profile/read-marks")
    @Transactional(readOnly = true)
    public ReadMarks readMarks(Authentication authentication, @RequestParam Long storyId) {
        User user = user(authentication);
        return new ReadMarks(storyId, marks(user.getId(), storyId));
    }

    // Thêm các chương đã đọc trên máy (chỉ thêm, không bớt); trả về toàn bộ chương đã đọc của truyện
    @PutMapping("/profile/read-marks")
    @Transactional
    public ReadMarks addReadMarks(Authentication authentication, @RequestBody ReadMarks body) {
        User user = lockedUser(authentication);
        if (body == null || body.storyId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu truyện.");
        List<Long> incoming = body.chapterIds() == null ? List.of() : body.chapterIds().stream().filter(Objects::nonNull).distinct().toList();
        if (incoming.size() > 2000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quá nhiều chương.");
        Set<Long> known = new HashSet<>(marks(user.getId(), body.storyId()));
        List<Long> fresh = incoming.stream().filter(id -> !known.contains(id)).toList();
        if (!fresh.isEmpty()) {
            // Chỉ nhận chương thật sự thuộc truyện
            List<Long> valid = entities.createQuery("""
                            select c.id from Chapter c where c.story.id = :story and c.id in :ids""", Long.class)
                    .setParameter("story", body.storyId()).setParameter("ids", fresh).getResultList();
            valid.forEach(id -> entities.persist(new ReadMark(user.getId(), body.storyId(), id)));
            known.addAll(valid);
        }
        return new ReadMarks(body.storyId(), known.stream().sorted().toList());
    }

    private List<Long> marks(String userId, Long storyId) {
        return entities.createQuery("""
                        select m.chapterId from ReadMark m where m.userId = :user and m.storyId = :story order by m.chapterId""", Long.class)
                .setParameter("user", userId).setParameter("story", storyId).getResultList();
    }

    // ---------- GM18: trang tác giả ----------
    public record AuthorPage(String name, long followers, boolean following, long totalViews, List<StoryItem> stories) {}

    @GetMapping("/authors")
    @Transactional(readOnly = true)
    public AuthorPage author(@RequestParam String name, Authentication authentication) {
        String key = AuthorService.key(name);
        if (key.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu tên tác giả.");
        List<Story> list = entities.createQuery("""
                        select s from Story s where lower(s.authorName) = :key and s.deletedAt is null and s.isPublished = true
                        order by s.id desc""", Story.class).setParameter("key", key).setMaxResults(100).getResultList();
        if (list.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tác giả.");
        String viewer = ReadingApiController.viewer(authentication);
        long views = list.stream().mapToLong(s -> s.getViewCount() == null ? 0 : s.getViewCount()).sum();
        return new AuthorPage(list.getFirst().getAuthorName().strip(), authors.followers(key), authors.following(viewer, key), views,
                list.stream().map(reading::storyItem).toList());
    }

    public record FollowRequest(String name) {}
    public record FollowState(String name, boolean following, long followers) {}
    public record FollowedAuthor(String name) {}

    @PutMapping("/profile/authors")
    @Transactional
    public FollowState follow(Authentication authentication, @RequestBody FollowRequest body) {
        return setFollow(authentication, body, true);
    }

    @DeleteMapping("/profile/authors")
    @Transactional
    public FollowState unfollow(Authentication authentication, @RequestParam String name) {
        return setFollow(authentication, new FollowRequest(name), false);
    }

    private FollowState setFollow(Authentication authentication, FollowRequest body, boolean on) {
        User user = lockedUser(authentication);
        String name = body == null ? null : body.name();
        String key = AuthorService.key(name);
        if (key.isEmpty() || key.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tên tác giả không hợp lệ.");
        long stories = entities.createQuery("""
                        select count(s) from Story s where lower(s.authorName) = :key and s.deletedAt is null and s.isPublished = true""", Long.class)
                .setParameter("key", key).getSingleResult();
        if (on && stories == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tác giả.");
        authors.follow(user.getId(), name, on);
        return new FollowState(name.strip(), on, authors.followers(key));
    }

    @GetMapping("/profile/authors")
    @Transactional(readOnly = true)
    public List<FollowedAuthor> followed(Authentication authentication) {
        User user = user(authentication);
        return authors.followed(user.getId()).stream().map(f -> new FollowedAuthor(f.getAuthorName())).toList();
    }

    // ---------- GM19: thống kê đọc và huy hiệu ----------
    public record DayCount(LocalDate day, long chapters) {}
    public record Badge(String key, String title, String description, boolean earned, long progress, long target) {}
    // featured: huy hiệu đang hiện cạnh tên khi bình luận (GM27), null = tự chọn huy hiệu khó nhất
    public record Achievements(long totalChapters, long weekChapters, List<DayCount> week, int streak, int bestStreak,
                               long comments, List<Badge> badges, String featured, String shown) {}
    public record FeaturedBadge(String key) {}

    // GM27: chọn huy hiệu hiện cạnh tên; key rỗng = để app tự chọn
    @PutMapping("/profile/featured-badge")
    @Transactional
    public Achievements featureBadge(Authentication authentication, @RequestBody(required = false) FeaturedBadge body) {
        User user = user(authentication);
        String key = body == null || body.key() == null || body.key().isBlank() ? null : body.key().strip();
        if (key != null) {
            var def = BadgeService.def(key).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Huy hiệu không tồn tại."));
            Achievements current = achievements(user.getId(), CheckInService.today());
            boolean earned = current.badges().stream().anyMatch(b -> b.key().equals(def.key()) && b.earned());
            if (!earned) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bạn chưa đạt huy hiệu này.");
        }
        user.setFeaturedBadge(key);
        entities.flush();
        return achievements(user.getId(), CheckInService.today());
    }

    @GetMapping("/profile/achievements")
    @Transactional(readOnly = true)
    public Achievements achievements(Authentication authentication) {
        User user = user(authentication);
        return achievements(user.getId(), CheckInService.today());
    }

    Achievements achievements(String userId, LocalDate today) {
        long total = entities.createQuery("select count(distinct d.chapterId) from DailyRead d where d.userId = :user", Long.class)
                .setParameter("user", userId).getSingleResult();
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        Map<LocalDate, Long> perDay = new HashMap<>();
        entities.createQuery("""
                        select d.day, count(d) from DailyRead d where d.userId = :user and d.day >= :from and d.day <= :to group by d.day""",
                        Object[].class)
                .setParameter("user", userId).setParameter("from", monday).setParameter("to", monday.plusDays(6))
                .getResultList().forEach(r -> perDay.put((LocalDate) r[0], (Long) r[1]));
        List<DayCount> week = new ArrayList<>();
        for (int i = 0; i < 7; i++) week.add(new DayCount(monday.plusDays(i), perDay.getOrDefault(monday.plusDays(i), 0L)));
        List<LocalDate> days = entities.createQuery("""
                        select distinct d.day from DailyRead d where d.userId = :user order by d.day""", LocalDate.class)
                .setParameter("user", userId).getResultList();
        int best = BadgeService.bestStreak(days);
        // Chuỗi hiện tại: đếm lùi từ ngày đọc cuối, chỉ tính nếu ngày đó là hôm nay hoặc hôm qua
        int run = 0;
        LocalDate previous = days.isEmpty() ? null : days.get(days.size() - 1);
        for (int i = days.size() - 1; i >= 0 && days.get(i).equals(previous.minusDays(days.size() - 1 - i)); i--) run++;
        int streak = previous != null && (previous.equals(today) || previous.equals(today.minusDays(1))) ? run : 0;
        long comments = entities.createQuery("""
                        select count(c) from Comment c where c.user.id = :user and c.deletedAt is null""", Long.class)
                .setParameter("user", userId).getSingleResult();
        BadgeService.Stats stats = new BadgeService.Stats(total, best, comments);
        List<Badge> badges = BadgeService.DEFS.stream()
                .map(d -> badge(d.key(), d.title(), d.description(), stats.value(d.metric()), d.target())).toList();
        long weekTotal = week.stream().mapToLong(DayCount::chapters).sum();
        User owner = entities.find(User.class, userId);
        String featured = owner == null ? null : owner.getFeaturedBadge();
        BadgeService.Shown shown = BadgeService.shown(featured, stats);
        return new Achievements(total, weekTotal, week, streak, best, comments, badges, featured, shown == null ? null : shown.key());
    }

    private static Badge badge(String key, String title, String description, long value, long target) {
        return new Badge(key, title, description, value >= target, Math.min(value, target), target);
    }

    private User user(Authentication authentication) {
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        return user;
    }

    private User lockedUser(Authentication authentication) {
        User user = entities.find(User.class, authentication.getName(), LockModeType.PESSIMISTIC_WRITE);
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập không còn hợp lệ.");
        }
        return user;
    }
}
