package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String>{
    Optional<User> findByUsernameIgnoreCaseAndDeletedAtIsNull(String username);
    Optional<User> findByEmailIgnoreCaseAndDeletedAtIsNull(String email);
    long countByDeletedAtIsNull();
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);

    List<User> findByDeletedAtIsNull();
    List<User> findByDeletedAtIsNotNull();

    // Khoá dòng khi cộng xu để hai lần bấm cùng lúc không nhận thưởng hai lần
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findLockedById(String id);
}
