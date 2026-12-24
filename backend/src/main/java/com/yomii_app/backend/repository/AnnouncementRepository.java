package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {
    List<Announcement> findTop50ByOrderByCreateAtDescIdDesc();

    // Truyện bị xóa hẳn: giữ lịch sử gửi, chỉ bỏ liên kết
    @Modifying
    @Query("update Announcement a set a.story = null where a.story.id = :storyId")
    int detachStory(@Param("storyId") Long storyId);
}
