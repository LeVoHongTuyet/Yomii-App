package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    Optional<Rating> findByUser_IdAndStory_Id(String userId, Long storyId);

    // [điểm trung bình, số lượt] của truyện, chỉ tính người dùng còn hoạt động
    @Query("select coalesce(avg(r.score), 0), count(r) from Rating r where r.story.id = :storyId and r.user.deletedAt is null")
    Object[] summary(@Param("storyId") Long storyId);

    @Modifying
    @Query("delete from Rating r where r.user.id = :userId")
    int deleteByUserId(@Param("userId") String userId);
}
