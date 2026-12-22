package com.yomii_app.backend.push;

import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

// Chương đã đăng trước khi có cột publishedAt (F11): lấy ngày tạo làm ngày đăng và coi như đã báo,
// để sửa một chương cũ không bị tính là chương mới. Chạy mỗi lần khởi động, lần sau không còn gì để đổi.
@Component
public class ChapterPublishBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ChapterPublishBackfill.class);
    private final EntityManager entities;
    private final TransactionTemplate transaction;

    public ChapterPublishBackfill(EntityManager entities, TransactionTemplate transaction) {
        this.entities = entities;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer changed = transaction.execute(status -> entities.createQuery(
                        "update Chapter c set c.publishedAt = coalesce(c.createAt, :now), c.notifiedAt = :now "
                                + "where c.isPublished = true and c.publishedAt is null")
                .setParameter("now", LocalDateTime.now()).executeUpdate());
        if (changed != null && changed > 0) log.info("Đã điền ngày đăng cho {} chương cũ", changed);
    }
}
