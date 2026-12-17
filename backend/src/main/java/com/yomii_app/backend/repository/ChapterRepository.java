            package com.yomii_app.backend.repository;

            import com.yomii_app.backend.entity.Chapter;
            import org.springframework.data.jpa.repository.JpaRepository;
            import org.springframework.stereotype.Repository;

            import java.util.List;
            import java.util.Optional;
            import jakarta.persistence.LockModeType;
            import org.springframework.data.jpa.repository.Lock;
            import org.springframework.data.jpa.repository.Query;
            import org.springframework.data.repository.query.Param;

            @Repository
            public interface ChapterRepository extends JpaRepository<Chapter, Long>{
                boolean existsByStory_IdAndChapterNumber(Long storyId, Long chapterNumber);
                boolean existsByStory_IdAndChapterNumberAndIdNot(Long storyId, Long chapterNumber, Long id);

                long countByDeletedAtIsNull();
                // Không đếm chương của truyện đang nằm trong thùng rác
                long countByDeletedAtIsNullAndStory_DeletedAtIsNull();


                boolean existsByStory_Id(Long storyId);
                List<Chapter> findByStory_Id(Long storyId);
                long countByStory_Id(Long storyId);
                long countByStory_IdAndDeletedAtIsNull(Long storyId);
                long countByStory_IdAndDeletedAt(Long storyId, java.time.LocalDateTime deletedAt);

                List<Chapter> findByDeletedAtIsNull();
                List<Chapter> findByDeletedAtIsNotNull();
                List<Chapter> findByStory_IdAndDeletedAtIsNullOrderByChapterNumberAsc(Long storyId);

                // Khóa chương trong lúc đánh số để hai đợt upload không bị trùng số trang
                @Lock(LockModeType.PESSIMISTIC_WRITE)
                @Query("select c from Chapter c where c.id = :id")
                Optional<Chapter> findByIdForUpdate(@Param("id") Long id);
            }
