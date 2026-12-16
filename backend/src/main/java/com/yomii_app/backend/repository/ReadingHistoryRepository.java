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
    boolean existsByUser_Id(String userId);
    boolean existsByChapter_Id(Long chapterId);
}
