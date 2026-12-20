package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.ReadingHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReadingHistoryRepository extends JpaRepository<ReadingHistory, Long>{

    List<ReadingHistory> findByDeletedAtIsNull();
    List<ReadingHistory> findByDeletedAtIsNotNull();

    boolean existsByStory_Id(Long storyId);
    long countByDeletedAtIsNull();
    List<ReadingHistory> findByStory_Id(Long storyId);
    long countByStory_Id(Long storyId);
    long countByStory_IdAndDeletedAtIsNull(Long storyId);
    long countByStory_IdAndDeletedAt(Long storyId, java.time.LocalDateTime deletedAt);
    boolean existsByUser_Id(String userId);
    List<ReadingHistory> findByUser_Id(String userId);
    boolean existsByChapter_Id(Long chapterId);
    List<ReadingHistory> findByChapter_Id(Long chapterId);
    long countByChapter_Id(Long chapterId);
    long countByChapter_IdAndDeletedAtIsNull(Long chapterId);
    long countByChapter_IdAndDeletedAt(Long chapterId, java.time.LocalDateTime deletedAt);
}
