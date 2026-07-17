package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ReportGenerationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReportGenerationLogRepository extends JpaRepository<ReportGenerationLog, Long> {

    Optional<ReportGenerationLog> findByTaskId(String taskId);

    List<ReportGenerationLog> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    Page<ReportGenerationLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}
