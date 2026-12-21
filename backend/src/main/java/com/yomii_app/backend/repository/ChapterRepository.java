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

                // Danh sách chương của một truyện trong trang quản trị, chia trang
                org.springframework.data.domain.Page<Chapter> findByStory_IdAndDeletedAtIsNull(
                        Long storyId, org.springframework.data.domain.Pageable pageable);

                // Vị trí của chương trong danh sách đã sắp theo số chương, để mở lại đúng trang
                @Query("select count(c) from Chapter c where c.story.id = :storyId and c.deletedAt is null"
                        + " and (c.chapterNumber < :number or (c.chapterNumber = :number and c.id < :id))")
                long countBefore(@Param("storyId") Long storyId, @Param("number") Long number, @Param("id") Long id);

                // Số chương đang dùng của từng truyện: [storyId, số chương]
                @Query("select c.story.id, count(c) from Chapter c where c.deletedAt is null and c.story is not null"
                        + " group by c.story.id")
                List<Object[]> countActiveByStory();

                // Chương trong thùng rác vẫn giữ số khi khôi phục.
                @Query("select c.story.id, max(c.chapterNumber) from Chapter c where c.story is not null group by c.story.id")
                List<Object[]> maxChapterNumberByStory();

                // Chương truyện tranh đang dùng, kèm truyện (chương truyện tranh không có nội dung chữ)
                @Query("select c from Chapter c join fetch c.story s where c.deletedAt is null and s.type = 'COMIC'")
                List<Chapter> findActiveComicChapters();

                // Khóa chương trong lúc đánh số để hai đợt upload không bị trùng số trang
                @Lock(LockModeType.PESSIMISTIC_WRITE)
                @Query("select c from Chapter c where c.id = :id")
                Optional<Chapter> findByIdForUpdate(@Param("id") Long id);
            }
