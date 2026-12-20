package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FavoriteRepository extends JpaRepository<Favorite, Long>{

    List<Favorite> findByDeletedAtIsNull();
    List<Favorite> findByDeletedAtIsNotNull();

    boolean existsByStory_Id(Long storyId);
    long countByDeletedAtIsNull();
    List<Favorite> findByStory_Id(Long storyId);
    long countByStory_Id(Long storyId);
    long countByStory_IdAndDeletedAtIsNull(Long storyId);
    long countByStory_IdAndDeletedAt(Long storyId, java.time.LocalDateTime deletedAt);
    boolean existsByUser_Id(String userId);
    List<Favorite> findByUser_Id(String userId);
    boolean existsByUser_IdAndStory_Id(String userId, Long storyId);
}
