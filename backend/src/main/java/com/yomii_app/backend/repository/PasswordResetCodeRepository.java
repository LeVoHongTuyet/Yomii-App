package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.PasswordResetCode;
import com.yomii_app.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PasswordResetCodeRepository extends JpaRepository<PasswordResetCode, Long> {
    Optional<PasswordResetCode> findFirstByUserAndUsedAtIsNullOrderByIdDesc(User user);

    Optional<PasswordResetCode> findFirstByUserOrderByIdDesc(User user);

    @Modifying
    @Query("update PasswordResetCode c set c.usedAt = :now where c.user = :user and c.usedAt is null")
    int closeOpenCodes(User user, LocalDateTime now);

    @Modifying
    @Query("delete from PasswordResetCode c where c.expiresAt < :before")
    int deleteExpiredBefore(LocalDateTime before);

    @Modifying
    @Query("delete from PasswordResetCode c where c.user.id = :userId")
    int deleteByUserId(@org.springframework.data.repository.query.Param("userId") String userId);
}
