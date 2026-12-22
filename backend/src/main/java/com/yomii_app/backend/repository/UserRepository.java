package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String>{
    Optional<User> findByUsernameIgnoreCaseAndDeletedAtIsNull(String username);
    long countByDeletedAtIsNull();
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findFirstByEmailIgnoreCaseAndDeletedAtIsNull(String email);

    List<User> findByDeletedAtIsNull();
    List<User> findByDeletedAtIsNotNull();
}
