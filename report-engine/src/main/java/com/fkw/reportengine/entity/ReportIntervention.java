package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报告内容兜底失败人工干预站内信（对应表 t_report_intervention）。
 *
 * <p>生成兜底重试用尽后内容仍缺失/降级时落一条 PENDING 记录，运营在管理端查看/处理。
 */
@Data
@Entity
@Table(name = "t_report_intervention", indexes = {
        @Index(name = "idx_intervention_status", columnList = "status"),
        @Index(name = "idx_intervention_task", columnList = "task_id")
})
public class ReportIntervention {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false, length = 64)
    private String taskId;

    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 缺失/降级板块（outputKey 或 meta.xxx，JSON 数组串） */
    @Column(name = "degraded_sections", columnDefinition = "TEXT")
    private String degradedSections;

    /** 降级原因摘要 */
    @Column(name = "reason", length = 500)
    private String reason;

    /** PENDING / RESOLVED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(columnDefinition = "TEXT")
    private String message;

    @Column(name = "handled_by", length = 64)
    private String handledBy;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.status == null) this.status = "PENDING";
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
