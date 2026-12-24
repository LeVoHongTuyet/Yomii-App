package com.yomii_app.backend.push;

import com.yomii_app.backend.entity.Chapter;
import com.yomii_app.backend.entity.PushDevice;
import com.yomii_app.backend.entity.Story;
import com.yomii_app.backend.repository.PushDeviceRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Chương mới của truyện yêu thích (F11): danh sách cho app tự hỏi, và gửi thông báo đẩy tới máy đã đăng ký.
@Service
public class NewChapterService {
    // Chương đăng lâu hơn mức này mà chưa báo (ví dụ truyện mới được đăng lại) thì không báo nữa
    static final int NOTIFY_WITHIN_DAYS = 3;
    static final int FEED_LIMIT = 20;

    public record NewChapter(Long storyId, String storyTitle, Long chapterId, Long chapterNumber,
                             String chapterTitle, long publishedAt) {}

    private final EntityManager entities;
    private final PushDeviceRepository devices;
    private final PushSender sender;
    private final com.yomii_app.backend.community.NoticeService notices;

    public NewChapterService(EntityManager entities, PushDeviceRepository devices, PushSender sender,
                             com.yomii_app.backend.community.NoticeService notices) {
        this.entities = entities;
        this.devices = devices;
        this.sender = sender;
        this.notices = notices;
    }

    // Chương đăng sau mốc since (mili giây) của các truyện người dùng đang yêu thích, mới nhất trước
    @Transactional(readOnly = true)
    public List<NewChapter> newChaptersFor(String userId, long since) {
        LocalDateTime after = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(Math.max(since, 0)),
                ZoneId.systemDefault());
        return entities.createQuery("select c from Chapter c, Favorite f where f.story = c.story "
                        + "and f.user.id = :user and f.deletedAt is null " + VISIBLE
                        + " and c.publishedAt > :after order by c.publishedAt desc, c.id desc", Chapter.class)
                .setParameter("user", userId).setParameter("after", after)
                .setMaxResults(FEED_LIMIT).getResultList().stream().map(NewChapterService::row).toList();
    }

    // Báo các chương vừa đăng mà chưa báo; trả số thông báo đã gửi
    @Transactional
    public int notifyPending() {
        LocalDateTime now = LocalDateTime.now();
        List<Chapter> pending = entities.createQuery("select c from Chapter c where c.notifiedAt is null "
                        + "and c.publishedAt is not null and c.publishedAt > :oldest " + VISIBLE
                        + " order by c.story.id, c.chapterNumber", Chapter.class)
                .setParameter("oldest", now.minusDays(NOTIFY_WITHIN_DAYS)).getResultList();
        // Chương quá cũ hoặc đã ẩn thì đánh dấu luôn để không bao giờ báo muộn
        entities.createQuery("update Chapter c set c.notifiedAt = :now where c.notifiedAt is null "
                        + "and c.publishedAt is not null and c.publishedAt <= :oldest")
                .setParameter("now", now).setParameter("oldest", now.minusDays(NOTIFY_WITHIN_DAYS)).executeUpdate();
        if (pending.isEmpty()) return 0;

        Map<Story, List<Chapter>> byStory = new LinkedHashMap<>();
        for (Chapter chapter : pending) byStory.computeIfAbsent(chapter.getStory(), s -> new ArrayList<>()).add(chapter);

        List<PushMessage> messages = new ArrayList<>();
        byStory.forEach((story, chapters) -> {
            Chapter latest = chapters.stream().max(Comparator.comparing(Chapter::getChapterNumber,
                    Comparator.nullsFirst(Comparator.naturalOrder()))).orElseThrow();
            String body = chapters.size() == 1 ? label(latest)
                    : chapters.size() + " chương mới, mới nhất: " + label(latest);
            Map<String, Object> data = Map.of("storyId", story.getId(), "chapterId", latest.getId(),
                    "type", story.getType() == null ? "" : story.getType());
            // Hộp thư trong app (GM11): mọi người đang yêu thích truyện, kể cả máy chưa bật thông báo đẩy
            notices.sendAll(entities.createQuery("select f.user from Favorite f where f.story.id = :id "
                            + "and f.deletedAt is null and f.user.deletedAt is null", com.yomii_app.backend.entity.User.class)
                    .setParameter("id", story.getId()).getResultList(),
                    com.yomii_app.backend.entity.Notice.CHAPTER, story.getTitle(), body, story.getId());
            for (PushDevice device : devices.findFollowersOf(story.getId())) {
                messages.add(new PushMessage(device.getToken(), story.getTitle(), body, data));
            }
            chapters.forEach(chapter -> chapter.setNotifiedAt(now));
        });
        if (!messages.isEmpty()) {
            Set<String> gone = sender.send(messages);
            if (!gone.isEmpty()) devices.deleteByTokenIn(gone);
        }
        return messages.size();
    }

    // Chương và truyện đang hiện cho người đọc
    private static final String VISIBLE = "and c.deletedAt is null and c.isPublished = true "
            + "and c.story.deletedAt is null and c.story.isPublished = true";

    private static String label(Chapter chapter) {
        String title = chapter.getTitle() == null ? "" : chapter.getTitle().strip();
        String number = chapter.getChapterNumber() == null ? "" : "Chương " + chapter.getChapterNumber();
        if (title.isEmpty()) return number;
        if (number.isEmpty() || title.toLowerCase().startsWith("chương")) return title;
        return number + " - " + title;
    }

    private static NewChapter row(Chapter chapter) {
        return new NewChapter(chapter.getStory().getId(), chapter.getStory().getTitle(), chapter.getId(),
                chapter.getChapterNumber(), chapter.getTitle(),
                chapter.getPublishedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    }
}
