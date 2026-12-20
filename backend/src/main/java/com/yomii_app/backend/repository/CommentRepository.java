package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long>{

    List<Comment> findByDeletedAtIsNull();
    List<Comment> findByDeletedAtIsNotNull();

    boolean existsByStory_Id(Long storyId);
    long countByDeletedAtIsNull();
    List<Comment> findByStory_Id(Long storyId);
    long countByStory_Id(Long storyId);
    long countByStory_IdAndDeletedAtIsNull(Long storyId);
    long countByStory_IdAndDeletedAt(Long storyId, java.time.LocalDateTime deletedAt);
    boolean existsByUser_Id(String userId);
    List<Comment> findByUser_Id(String userId);
}
