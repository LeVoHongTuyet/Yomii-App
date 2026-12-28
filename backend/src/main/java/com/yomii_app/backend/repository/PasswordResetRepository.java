package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.PasswordReset;
import com.yomii_app.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, Long> {
    Optional<PasswordReset> findFirstByUserOrderByIdDesc(User user);

    Optional<PasswordReset> findByTokenHash(String tokenHash);

    @Modifying
    @Transactional
    @Query("delete from PasswordReset r where r.user = :user")
    void deleteByUser(User user);

    @Modifying
    @Transactional
    @Query("delete from PasswordReset r where r.user = :user and r.id <> :keep")
    void deleteByUserAndIdNot(User user, Long keep);
}
