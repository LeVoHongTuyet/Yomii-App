package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FavoriteRepository extends JpaRepository<Favorite, Long>{

    List<Favorite> findByDeletedAtIsNull();
    List<Favorite> findByDeletedAtIsNotNull();
}
