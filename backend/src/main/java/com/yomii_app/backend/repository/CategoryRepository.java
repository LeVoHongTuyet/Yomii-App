package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long>{
    long countByDeletedAtIsNull();
    List<Category> findByNameIgnoreCase(String name);
    List<Category> findBySlug(String slug);

    List<Category> findByDeletedAtIsNull();
    List<Category> findByDeletedAtIsNotNull();
    List<Category> findByDeletedAtIsNullAndStatusTrueOrderByNameAsc();

}
