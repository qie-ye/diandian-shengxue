package com.fkw.reportengine.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报告生成日志实体
 *
 * 对应表: t_report_generation_log
 * 记录每次报告生成的完整生命周期，包括任务状态、耗时、AI消耗、生成的HTML/PDF等。
 * 用于生成追踪、能耗统计和问题排查。
 */
@Data
@Entity
@Table(name = "t_report_generation_log", indexes = {
        @Index(name = "idx_task_id", columnList = "task_id"),
        @Index(name = "idx_template_code", columnList = "template_code"),
        @Index(name = "idx_student_id", columnList = "student_id")
})
public class ReportGenerationLog {

    /** 主键ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 任务ID（UUID），唯一标识一次生成任务 */
    @Column(name = "task_id", nullable = false, length = 64)
    private String taskId;

    /** 使用的模板编码 */
    @Column(name = "template_code", nullable = false, length = 50)
    private String templateCode;

    /** 学生ID */
    @Column(name = "student_id", nullable = false)
    private Long studentId;

    /** 发起生成的用户ID */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 报告等级/会员级别 */
    @Column(nullable = false)
    private Integer level;

    /** 生成状态（PENDING/GENERATING/SUCCESS/FAILED） */
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private GenerationStatus status;

    /** 生成的HTML报告内容 */
    @Column(name = "html_content", columnDefinition = "LONGTEXT")
    private String htmlContent;

    /** 导出的PDF文件URL */
    @Column(name = "pdf_url", length = 500)
    private String pdfUrl;

    /** 报告名称（生成时固化） */
    @Column(name = "report_title", length = 255)
    private String reportTitle;

    /** 消耗的能量点数 */
    @Column(name = "energy_cost")
    private Integer energyCost;

    /** AI调用消耗的Token数 */
    @Column(name = "ai_tokens_used")
    private Integer aiTokensUsed;

    /** 总耗时（毫秒） */
    @Column(name = "total_cost_ms")
    private Long totalCostMs;

    /** 真实计算耗时（不含仪式等待，毫秒），AUTO 统计的数据源 */
    @Column(name = "real_compute_ms")
    private Long realComputeMs;

    /** 参考可见时刻（epoch ms，submit 时固化，避免运营改配置后篡改历史卡片） */
    @Column(name = "visible_time")
    private Long visibleTime;

    /** 运营审核状态：PENDING/APPROVED/AUTO_RELEASED（NULL=未启用） */
    @Column(name = "review_status", length = 20)
    private String reviewStatus;

    /** 审核截止时刻(epoch ms)，超时未放行自动展示 */
    @Column(name = "review_until")
    private Long reviewUntil;

    /** 放行人 */
    @Column(name = "reviewed_by", length = 64)
    private String reviewedBy;

    /** 放行时间 */
    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    /** 数据上下文快照（JSON），记录生成时使用的输入数据，用于问题复现 */
    @Column(name = "data_context_snapshot", columnDefinition = "LONGTEXT", length = Integer.MAX_VALUE)
    private String dataContextSnapshot;

    /** 用户评分 */
    private Integer rating;

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 更新时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** JPA持久化前自动设置创建时间和更新时间 */
    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    /** JPA更新前自动刷新更新时间 */
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    /** 报告生成状态枚举 */
    public enum GenerationStatus {
        /** 待处理 */
        PENDING,
        /** 生成中 */
        GENERATING,
        /** 生成成功 */
        SUCCESS,
        /** 生成失败 */
        FAILED
    }
}
