package com.yomii_app.backend.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

// Mỗi phút xem có chương mới đăng chưa báo không (F11). Gom theo truyện nên đăng nhiều chương một lúc
// chỉ ra một thông báo. Tắt bằng app.push.enabled=false (test tự gọi notifyPending).
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.push.enabled", havingValue = "true", matchIfMissing = true)
public class NewChapterScheduler {
    private static final Logger log = LoggerFactory.getLogger(NewChapterScheduler.class);
    private final NewChapterService service;
    private final com.yomii_app.backend.service.ChapterScheduleService schedule;

    public NewChapterScheduler(NewChapterService service, com.yomii_app.backend.service.ChapterScheduleService schedule) {
        this.service = service;
        this.schedule = schedule;
    }

    @Scheduled(initialDelayString = "${app.push.initial-delay-ms:30000}", fixedDelayString = "${app.push.delay-ms:60000}")
    public void run() {
        try {
            // Đăng các chương hẹn giờ đã tới giờ (GA5) trước, để báo luôn trong lượt này
            int published = schedule.publishDue();
            if (published > 0) log.info("Đã đăng {} chương hẹn giờ", published);
            int sent = service.notifyPending();
            if (sent > 0) log.info("Đã gửi {} thông báo chương mới", sent);
        } catch (RuntimeException e) {
            log.warn("Không báo được chương mới: {}", e.getMessage());
        }
    }
}
