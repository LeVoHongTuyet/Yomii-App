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

    public NewChapterScheduler(NewChapterService service) {
        this.service = service;
    }

    @Scheduled(initialDelayString = "${app.push.initial-delay-ms:30000}", fixedDelayString = "${app.push.delay-ms:60000}")
    public void run() {
        try {
            int sent = service.notifyPending();
            if (sent > 0) log.info("Đã gửi {} thông báo chương mới", sent);
        } catch (RuntimeException e) {
            log.warn("Không báo được chương mới: {}", e.getMessage());
        }
    }
}
