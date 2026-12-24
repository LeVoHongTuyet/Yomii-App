package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Banner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BannerRepository extends JpaRepository<Banner, Long> {
    @Query("select b from Banner b join fetch b.story order by b.sortOrder, b.id")
    List<Banner> listForAdmin();

    // Banner đang bật của truyện còn hiện cho người đọc
    @Query("""
            select b from Banner b join fetch b.story s
            where b.active = true and s.deletedAt is null and s.isPublished = true
            order by b.sortOrder, b.id
            """)
    List<Banner> visible();

    @Modifying
    @Query("delete from Banner b where b.story.id = :storyId")
    int deleteByStoryId(@Param("storyId") Long storyId);
}
