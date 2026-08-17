package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ReportGenerationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 报告生成日志数据访问层
 *
 * 对应表: t_report_generation_log
 * 提供按任务ID、学生ID、用户ID查询生成记录的能力。
 */
@Repository
public interface ReportGenerationLogRepository extends JpaRepository<ReportGenerationLog, Long> {

    /**
     * 按任务ID查询生成记录
     *
     * @param taskId 任务UUID
     * @return 对应的生成记录
     */
    Optional<ReportGenerationLog> findByTaskId(String taskId);

    /**
     * 按学生ID查询所有生成记录（按时间倒序）
     *
     * @param studentId 学生ID
     * @return 该学生的生成记录列表
     */
    List<ReportGenerationLog> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    /**
     * 按学生ID查询所有生成记录（按时间倒序）——列表投影，只取展示所需字段，
     * 不加载 html_content / data_context_snapshot 两个 LONGTEXT 大字段（避免远程 DB 大字段全量传输导致列表接口超时）。
     *
     * @param studentId 学生ID
     * @return 该学生的生成记录投影列表
     */
    List<GenerationLogSummary> findSummaryByStudentIdOrderByCreatedAtDesc(Long studentId);

    /** 列表投影：只取列表展示所需字段，排除 LONGTEXT 大字段 */
    interface GenerationLogSummary {
        String getTaskId();
        String getTemplateCode();
        ReportGenerationLog.GenerationStatus getStatus();
        String getPdfUrl();
        String getReportTitle();
        Long getVisibleTime();
        LocalDateTime getCreatedAt();
        /** 运营审核状态：null=未启用；PENDING=待审核；APPROVED=放行；AUTO_RELEASED=超时自动放行 */
        String getReviewStatus();
    }

    /**
     * 按用户ID分页查询生成记录（按时间倒序）
     *
     * @param userId   用户ID
     * @param pageable 分页参数
     * @return 该用户的生成记录分页
     */
    Page<ReportGenerationLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}
