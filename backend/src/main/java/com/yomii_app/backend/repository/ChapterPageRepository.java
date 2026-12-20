package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.ChapterPage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface ChapterPageRepository extends JpaRepository<ChapterPage, Long>{

    List<ChapterPage> findByDeletedAtIsNull();
    List<ChapterPage> findByDeletedAtIsNotNull();
    List<ChapterPage> findByDeletedAtIsNullOrderByChapter_IdAscPageNumberAsc();
    List<ChapterPage> findByChapter_IdAndDeletedAtIsNullOrderByPageNumberAsc(Long chapterId);

    // Chỉ tính trang đang sử dụng, không tính trang trong thùng rác
    long countByChapter_IdAndDeletedAtIsNull(Long chapterId);

    // Số trang đang dùng của từng chương: [chapterId, số trang]
    @Query("select p.chapter.id, count(p) from ChapterPage p where p.deletedAt is null and p.chapter is not null"
            + " group by p.chapter.id")
    List<Object[]> countActiveByChapter();

    @Query("select p.chapter.id from ChapterPage p where p.id = :pageId")
    Long findChapterId(@Param("pageId") Long pageId);

    boolean existsByChapter_Id(Long chapterId);
    List<ChapterPage> findByChapter_Id(Long chapterId);
    List<ChapterPage> findByChapter_Story_Id(Long storyId);
    long countByChapter_Story_Id(Long storyId);
    long countByChapter_Story_IdAndDeletedAtIsNull(Long storyId);
    long countByChapter_Story_IdAndDeletedAt(Long storyId, java.time.LocalDateTime deletedAt);
    long countByChapter_Id(Long chapterId);
    long countByChapter_IdAndDeletedAt(Long chapterId, java.time.LocalDateTime deletedAt);
    long countByImageUrl(String imageUrl);
}
