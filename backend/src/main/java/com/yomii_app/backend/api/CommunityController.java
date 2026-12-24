package com.yomii_app.backend.api;

import com.yomii_app.backend.dto.api.ReadingDtos.StoryItem;
import com.yomii_app.backend.entity.Comment;
import com.yomii_app.backend.entity.Rating;
import com.yomii_app.backend.entity.Report;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.entity.User;
import com.yomii_app.backend.repository.NoticeRepository;
import com.yomii_app.backend.repository.RatingRepository;
import com.yomii_app.backend.repository.ReportRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

// Đánh giá truyện (GM2), bảng xếp hạng (GM3), báo cáo vi phạm (GM4), hộp thư thông báo (GM11)
@RestController
@RequestMapping("/api/v1")
public class CommunityController {
    static final Set<String> REASONS = Set.of("SPAM", "OFFENSIVE", "SPOILER", "COPYRIGHT", "WRONG_INFO", "OTHER");
    static final int RANK_SIZE = 20;

    private final EntityManager entities;
    private final ReadingApiService reading;
    private final RatingRepository ratings;
    private final ReportRepository reports;
    private final NoticeRepository notices;

    public CommunityController(EntityManager entities, ReadingApiService reading, RatingRepository ratings,
                               ReportRepository reports, NoticeRepository notices) {
        this.entities = entities;
        this.reading = reading;
        this.ratings = ratings;
        this.reports = reports;
        this.notices = notices;
    }

    // ---------- GM2: đánh giá ----------
    public record RatingSummary(double average, long count, Integer mine) {}
    public record RatingRequest(@NotNull(message = "Vui lòng chọn số sao.")
                                @Min(value = 1, message = "Số sao từ 1 đến 5.")
                                @Max(value = 5, message = "Số sao từ 1 đến 5.") Integer score) {}

    @GetMapping("/stories/{id}/rating")
    @Transactional(readOnly = true)
    public RatingSummary rating(@PathVariable Long id, Authentication authentication) {
        reading.visibleStory(id);
        String userId = authentication == null
                || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken
                ? null : authentication.getName();
        return summary(id, userId);
    }

    @PutMapping("/stories/{id}/rating")
    @Transactional
    public RatingSummary rate(@PathVariable Long id, @Valid @RequestBody RatingRequest request,
                              Authentication authentication) {
        Story story = reading.visibleStory(id);
        User user = activeUser(authentication);
        Rating rating = ratings.findByUser_IdAndStory_Id(user.getId(), id).orElseGet(() -> {
            Rating created = new Rating();
            created.setUser(user);
            created.setStory(story);
            return created;
        });
        rating.setScore(request.score());
        ratings.saveAndFlush(rating);
        return summary(id, user.getId());
    }

    @DeleteMapping("/stories/{id}/rating")
    @Transactional
    public RatingSummary unrate(@PathVariable Long id, Authentication authentication) {
        reading.visibleStory(id);
        User user = activeUser(authentication);
        ratings.findByUser_IdAndStory_Id(user.getId(), id).ifPresent(r -> {
            ratings.delete(r);
            ratings.flush();
        });
        return summary(id, user.getId());
    }

    private RatingSummary summary(Long storyId, String userId) {
        Object[] row = ratings.summary(storyId);
        if (row.length == 1 && row[0] instanceof Object[] inner) row = inner;
        double average = row[0] == null ? 0 : ((Number) row[0]).doubleValue();
        long count = row[1] == null ? 0 : ((Number) row[1]).longValue();
        Integer mine = userId == null ? null
                : ratings.findByUser_IdAndStory_Id(userId, storyId).map(Rating::getScore).orElse(null);
        return new RatingSummary(Math.round(average * 10) / 10.0, count, mine);
    }

    // ---------- GM3: bảng xếp hạng ----------
    public record RankItem(int rank, StoryItem story, double value, long count) {}

    // metric: views | favorites | rating; period: day | week | month | all
    @GetMapping("/rankings")
    @Transactional(readOnly = true)
    public List<RankItem> rankings(@RequestParam(defaultValue = "views") String metric,
                                   @RequestParam(defaultValue = "week") String period) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        LocalDate from = switch (period) {
            case "day" -> today;
            case "week" -> today.minusDays(6);
            case "month" -> today.minusDays(29);
            case "all" -> null;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng thời gian không hợp lệ.");
        };
        String visible = " s.deletedAt is null and s.isPublished = true ";
        String jpql = switch (metric) {
            case "views" -> from == null
                    ? "select s, s.viewCount, s.viewCount from Story s where" + visible
                      + "and s.viewCount > 0 order by s.viewCount desc, s.id"
                    : "select s, sum(d.views), sum(d.views) from StoryViewDay d join d.story s where" + visible
                      + "and d.day >= :from group by s order by sum(d.views) desc, s.id";
            case "favorites" -> "select s, count(f), count(f) from Favorite f join f.story s where" + visible
                    + "and f.deletedAt is null and f.user.deletedAt is null"
                    + (from == null ? "" : " and f.createAt >= :from")
                    + " group by s order by count(f) desc, s.id";
            case "rating" -> "select s, avg(r.score), count(r) from Rating r join r.story s where" + visible
                    + "and r.user.deletedAt is null" + (from == null ? "" : " and r.updateAt >= :from")
                    + " group by s order by avg(r.score) desc, count(r) desc, s.id";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại xếp hạng không hợp lệ.");
        };
        var query = entities.createQuery(jpql, Object[].class).setMaxResults(RANK_SIZE);
        if (from != null) {
            // Lượt xem lưu theo ngày; yêu thích và đánh giá lưu theo thời điểm
            query.setParameter("from", "views".equals(metric) ? from : from.atStartOfDay());
        }
        List<Object[]> rows = query.getResultList();
        List<RankItem> result = new java.util.ArrayList<>();
        for (Object[] row : rows) {
            double value = row[1] == null ? 0 : ((Number) row[1]).doubleValue();
            long count = row[2] == null ? 0 : ((Number) row[2]).longValue();
            if ("rating".equals(metric)) value = Math.round(value * 10) / 10.0;
            result.add(new RankItem(result.size() + 1, reading.storyItem((Story) row[0]), value, count));
        }
        return result;
    }

    // ---------- GM4: báo cáo vi phạm ----------
    public record ReportRequest(
            @NotBlank(message = "Thiếu loại nội dung.") String type,
            @NotNull(message = "Thiếu nội dung cần báo cáo.") Long targetId,
            @NotBlank(message = "Vui lòng chọn lý do.") String reason,
            @Size(max = 255, message = "Ghi chú tối đa 255 ký tự.") String note) {}

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public void report(@Valid @RequestBody ReportRequest request, Authentication authentication) {
        User user = activeUser(authentication);
        if (!REASONS.contains(request.reason())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lý do không hợp lệ.");
        }
        Report report = new Report();
        report.setReporter(user);
        report.setReason(request.reason());
        String note = request.note() == null ? null : request.note().strip();
        report.setNote(note == null || note.isEmpty() ? null : note);
        switch (request.type()) {
            case "STORY" -> {
                Story story = reading.visibleStory(request.targetId());
                // Đã báo cáo và admin chưa xử lý thì không tạo thêm
                if (reports.existsByReporter_IdAndStory_IdAndCommentIsNullAndStatus(user.getId(), story.getId(), Report.PENDING)) return;
                report.setStory(story);
            }
            case "COMMENT" -> {
                Comment comment = entities.find(Comment.class, request.targetId());
                if (comment == null || comment.getDeletedAt() != null || !Boolean.TRUE.equals(comment.getStatus())) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bình luận.");
                }
                if (comment.getUser() != null && user.getId().equals(comment.getUser().getId())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bạn không thể báo cáo bình luận của mình.");
                }
                if (reports.existsByReporter_IdAndComment_IdAndStatus(user.getId(), comment.getId(), Report.PENDING)) return;
                report.setComment(comment);
                report.setStory(comment.getStory());
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại nội dung không hợp lệ.");
        }
        reports.save(report);
    }

    // ---------- GM11: hộp thư thông báo ----------
    public record NoticeItem(Long id, String kind, String title, String body, Long storyId,
                             LocalDateTime createdAt, boolean read) {}
    public record Inbox(long unread, List<NoticeItem> items) {}

    @GetMapping("/profile/notices")
    @Transactional(readOnly = true)
    public Inbox notices(Authentication authentication) {
        User user = activeUser(authentication);
        var items = notices.latest(user.getId(), PageRequest.of(0, 50)).stream()
                .map(n -> new NoticeItem(n.getId(), n.getKind(), n.getTitle(), n.getBody(), n.getStoryId(),
                        n.getCreateAt(), n.getReadAt() != null)).toList();
        return new Inbox(notices.countByUser_IdAndReadAtIsNull(user.getId()), items);
    }

    @GetMapping("/profile/notices/unread")
    @Transactional(readOnly = true)
    public long unreadNotices(Authentication authentication) {
        return notices.countByUser_IdAndReadAtIsNull(activeUser(authentication).getId());
    }

    @PutMapping("/profile/notices/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void readNotices(Authentication authentication) {
        notices.markAllRead(activeUser(authentication).getId(), LocalDateTime.now());
    }

    private User activeUser(Authentication authentication) {
        if (authentication == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập.");
        User user = entities.find(User.class, authentication.getName());
        if (user == null || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập lại.");
        }
        return user;
    }
}
