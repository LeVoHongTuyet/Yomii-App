package com.yomii_app.backend.service;

import com.yomii_app.backend.entity.Chapter;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// Hẹn giờ đăng chương (GA5): tới giờ thì đăng, rồi NewChapterService báo cho người theo dõi như chương đăng tay
@Service
public class ChapterScheduleService {
    private final EntityManager entities;

    public ChapterScheduleService(EntityManager entities) {
        this.entities = entities;
    }

    @Transactional
    public int publishDue() {
        List<Chapter> due = entities.createQuery("""
                select c from Chapter c where c.scheduledAt is not null and c.scheduledAt <= :now
                  and c.deletedAt is null
                """, Chapter.class).setParameter("now", LocalDateTime.now()).getResultList();
        for (Chapter chapter : due) {
            chapter.setPublished(true);
            chapter.setPublishedAt(chapter.getScheduledAt());
            chapter.setScheduledAt(null);
        }
        return due.size();
    }
}
