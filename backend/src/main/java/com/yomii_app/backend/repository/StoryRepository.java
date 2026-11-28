package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Category;
import com.yomii_app.backend.entity.Story;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface StoryRepository extends JpaRepository<Story, Long>{

}
