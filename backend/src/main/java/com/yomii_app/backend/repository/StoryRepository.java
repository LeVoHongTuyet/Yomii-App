package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Story;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;

@Repository
public interface StoryRepository extends JpaRepository<Story, Long>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<Story> {
    List<Story> findByHasChaptersFalse();

    // Cộng lượt xem ngay trong database để nhiều người đọc cùng lúc không bị mất lượt
    @org.springframework.data.jpa.repository.Modifying
    @Query("update Story s set s.viewCount = coalesce(s.viewCount, 0) + 1 where s.id = :id")
    void increaseViewCount(@Param("id") Long id);

    // Lượt xem theo ngày cho bảng xếp hạng (GM3)
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "insert into story_view_day (story_id, view_day, views) values (:id, :day, 1) "
            + "on duplicate key update views = views + 1", nativeQuery = true)
    void addDailyView(@Param("id") Long id, @Param("day") java.time.LocalDate day);

    @org.springframework.data.jpa.repository.Modifying
    @Query("delete from StoryViewDay d where d.story.id = :id")
    void deleteDailyViews(@Param("id") Long id);
    List<Story> findBySlug(String slug);
    // Serialize chapter numbering changes for the same story.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Story s where s.id = :id")
    Optional<Story> findByIdForChapterUpdate(@Param("id") Long id);

    //pagination: chỉ lấy số truyện cần hiển thị ở trang hiện tại.
    Page<Story> findByDeletedAtIsNull(Pageable pageable);
    Page<Story> findByDeletedAtIsNullAndTitleContainingIgnoreCase(String keyword, Pageable pageable);

    long countByDeletedAtIsNull();
    long countByCoverImage(String coverImage);
    List<Story> findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc();
    List<Story> findTop5ByDeletedAtIsNullOrderByViewCountDescIdDesc();

    // Tổng lượt xem của các truyện đang dùng
    @Query("select coalesce(sum(s.viewCount), 0) from Story s where s.deletedAt is null")
    long sumViewCount();

    //search: tìm tên không phân biệt hoa/thường, loại truyện trong thùng rác.
    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNullAndTitleContainingIgnoreCase(String keyword);

    boolean existsByCategories_Id(Long categoryId);

    // Số truyện chưa bị xóa đang gắn thể loại này
    long countByCategories_IdAndDeletedAtIsNull(Long categoryId);

    // Số truyện đang dùng của từng thể loại: mỗi dòng là [id thể loại, số truyện]
    @Query("select c.id, count(s) from Story s join s.categories c where s.deletedAt is null group by c.id")
    List<Object[]> countStoriesPerCategory();

    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNull();
    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNotNull();

    @Override
    @EntityGraph(attributePaths = "categories")
    Optional<Story> findById(Long id);
}
