package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Notice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    @Query("select n from Notice n where n.user.id = :userId order by n.createAt desc, n.id desc")
    List<Notice> latest(@Param("userId") String userId, Pageable page);

    long countByUser_IdAndReadAtIsNull(String userId);

    @Modifying
    @Query("update Notice n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(@Param("userId") String userId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from Notice n where n.user.id = :userId")
    int deleteByUserId(@Param("userId") String userId);
}
