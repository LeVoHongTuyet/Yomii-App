package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.UserNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {
    List<UserNotification> findTop50ByUserIdOrderByCreatedAtDescIdDesc(String userId);

    long countByUserIdAndReadAtIsNull(String userId);

    @Modifying(clearAutomatically = true)
    @Query("update UserNotification n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(String userId, Instant now);
}
