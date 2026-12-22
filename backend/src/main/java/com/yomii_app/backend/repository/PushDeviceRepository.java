package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.PushDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {
    Optional<PushDevice> findByToken(String token);

    List<PushDevice> findByUser_Id(String userId);

    // Máy của những người đang yêu thích truyện (bỏ lượt yêu thích và tài khoản trong thùng rác)
    @Query("select d from PushDevice d, Favorite f where f.user = d.user and f.story.id = :storyId "
            + "and f.deletedAt is null and d.user.deletedAt is null")
    List<PushDevice> findFollowersOf(@Param("storyId") Long storyId);

    @Modifying
    @Query("delete from PushDevice d where d.token in :tokens")
    int deleteByTokenIn(@Param("tokens") Collection<String> tokens);
}
