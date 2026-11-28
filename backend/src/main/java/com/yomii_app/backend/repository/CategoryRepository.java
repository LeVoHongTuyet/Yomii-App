package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long>{

}
