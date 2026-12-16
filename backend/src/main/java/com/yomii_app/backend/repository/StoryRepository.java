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
public interface StoryRepository extends JpaRepository<Story, Long>{
    // Serialize chapter numbering changes for the same story.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Story s where s.id = :id")
    Optional<Story> findByIdForChapterUpdate(@Param("id") Long id);

    //pagination: chỉ lấy số truyện cần hiển thị ở trang hiện tại.
    Page<Story> findByDeletedAtIsNull(Pageable pageable);
    Page<Story> findByDeletedAtIsNullAndTitleContainingIgnoreCase(String keyword, Pageable pageable);

    long countByDeletedAtIsNull();
    List<Story> findTop5ByDeletedAtIsNullOrderByCreateAtDescIdDesc();

    //search: tìm tên không phân biệt hoa/thường, loại truyện trong thùng rác.
    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNullAndTitleContainingIgnoreCase(String keyword);

    boolean existsByCategories_Id(Long categoryId);

    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNull();
    @EntityGraph(attributePaths = "categories")
    List<Story> findByDeletedAtIsNotNull();

    @Override
    @EntityGraph(attributePaths = "categories")
    Optional<Story> findById(Long id);
}
