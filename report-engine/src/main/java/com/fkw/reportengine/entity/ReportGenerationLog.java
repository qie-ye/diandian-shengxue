package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_report_generation_log", indexes = {
        @Index(name = "idx_task_id", columnList = "task_id"),
        @Index(name = "idx_template_code", columnList = "template_code"),
        @Index(name = "idx_student_id", columnList = "student_id")
})
public class ReportGenerationLog {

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

    @Column(nullable = false)
    private Integer level;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private GenerationStatus status;

    @Column(name = "html_content", columnDefinition = "LONGTEXT")
    private String htmlContent;

    @Column(name = "pdf_url", length = 500)
    private String pdfUrl;

    @Column(name = "energy_cost")
    private Integer energyCost;

    @Column(name = "ai_tokens_used")
    private Integer aiTokensUsed;

    @Column(name = "total_cost_ms")
    private Long totalCostMs;

    @Column(name = "data_context_snapshot", columnDefinition = "LONGTEXT", length = Integer.MAX_VALUE)
    private String dataContextSnapshot;

    private Integer rating;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public enum GenerationStatus {
        PENDING, GENERATING, SUCCESS, FAILED
    }
}
