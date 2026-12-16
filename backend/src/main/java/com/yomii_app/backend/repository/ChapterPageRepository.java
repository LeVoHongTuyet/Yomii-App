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

    @Query("select p.chapter.id from ChapterPage p where p.id = :pageId")
    Long findChapterId(@Param("pageId") Long pageId);

    boolean existsByChapter_Id(Long chapterId);
    long countByImageUrl(String imageUrl);
}
