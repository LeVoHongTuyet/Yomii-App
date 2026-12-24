package com.yomii_app.backend.repository;

import com.yomii_app.backend.entity.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long> {
    @Query("select r from Report r order by case when r.status = 'PENDING' then 0 else 1 end, r.createAt desc, r.id desc")
    List<Report> listForAdmin();

    long countByStatus(String status);

    boolean existsByReporter_IdAndStory_IdAndCommentIsNullAndStatus(String reporterId, Long storyId, String status);

    boolean existsByReporter_IdAndComment_IdAndStatus(String reporterId, Long commentId, String status);

    boolean existsByComment_Id(Long commentId);

    @Modifying
    @Query("delete from Report r where r.reporter.id = :userId")
    int deleteByReporterId(@Param("userId") String userId);

    @Modifying
    @Query("delete from Report r where r.comment.id = :commentId")
    int deleteByCommentId(@Param("commentId") Long commentId);
}
