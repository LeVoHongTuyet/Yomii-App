package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.CoinTopUp;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoinTopUpRepository extends JpaRepository<CoinTopUp, Long> {
    boolean existsByCode(String code);
}
