package com.fkw.reportengine.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * 报告审计日志服务
 *
 * 写入两张表:
 * 1. t_report_generation_log - 每次生成的详细日志 (追加快照JSON)
 * 2. t_biz_event - 商业化埋点事件
 *
 * 异步写入，不阻塞主流程。
 */
@Slf4j
@Service
public class ReportAuditService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public ReportAuditService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 记录生成开始
     */
    @Async("auditExecutor")
    public void logGenerationStart(Long logId, Long templateId, String templateVersion,
            Long userId, Long studentId, Integer level) {
        try {
            // 插入主记录
            jdbcTemplate.update(
                "INSERT INTO t_report_generation_log " +
                "(id, template_id, template_version, user_id, student_id, report_type, status, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, 0, NOW())",
                logId, templateId, templateVersion, userId, studentId,
                MultiLevelRenderer.getLevelName(level)
            );

            // 写入开始快照
            writePhaseSnapshot(logId, "START", "generation_started", null);

        } catch (Exception e) {
            log.error("[Audit] 记录生成开始失败: logId={}, error={}", logId, e.getMessage());
        }
    }

    /**
     * 记录生成阶段快照
     */
    @Async("auditExecutor")
    public void writePhaseSnapshot(Long logId, String phase, String status, Object detail) {
        try {
            String snapshot = objectMapper.writeValueAsString(
                java.util.Map.of("phase", phase, "status", status,
                    "detail", detail != null ? detail : "",
                    "timestamp", System.currentTimeMillis())
            );

            jdbcTemplate.update(
                "UPDATE t_report_generation_log SET " +
                "phase_snapshot = JSON_MERGE_PATCH(COALESCE(phase_snapshot, '{}'), ?), " +
                "updated_at = NOW() " +
                "WHERE id = ?",
                "{\"" + phase + "\":" + snapshot + "}", logId
            );

            log.debug("[Audit] 阶段快照: logId={}, phase={}, status={}", logId, phase, status);

        } catch (Exception e) {
            log.error("[Audit] 写入快照失败: logId={}, error={}", logId, e.getMessage());
        }
    }

    /**
     * 记录生成完成
     */
    @Async("auditExecutor")
    public void logGenerationComplete(Long logId, int generationTimeSec, int fileSizeKb,
            String fileUrl, int aiTokenUsed, boolean fallbackTriggered, String fallbackReason) {
        try {
            jdbcTemplate.update(
                "UPDATE t_report_generation_log SET " +
                "status = 1, generation_time = ?, file_size = ?, file_url = ?, " +
                "ai_token_used = ?, fallback_triggered = ?, fallback_reason = ?, " +
                "completed_at = NOW() " +
                "WHERE id = ?",
                generationTimeSec, fileSizeKb, fileUrl,
                aiTokenUsed, fallbackTriggered ? 1 : 0,
                fallbackReason != null ? fallbackReason : "", logId
            );

            // 写入完成快照
            writePhaseSnapshot(logId, "COMPLETE", "success",
                java.util.Map.of("fileSizeKb", fileSizeKb, "aiTokenUsed", aiTokenUsed));

            log.info("[Audit] 生成完成: logId={}, time={}s, size={}KB, aiToken={}",
                logId, generationTimeSec, fileSizeKb, aiTokenUsed);

        } catch (Exception e) {
            log.error("[Audit] 记录完成失败: logId={}, error={}", logId, e.getMessage());
        }
    }

    /**
     * 记录生成失败
     */
    @Async("auditExecutor")
    public void logGenerationFailed(Long logId, String errorMsg) {
        try {
            jdbcTemplate.update(
                "UPDATE t_report_generation_log SET " +
                "status = 2, error_msg = ?, completed_at = NOW() " +
                "WHERE id = ?",
                errorMsg, logId
            );

            writePhaseSnapshot(logId, "COMPLETE", "failed",
                java.util.Map.of("error", errorMsg));

            log.warn("[Audit] 生成失败: logId={}, error={}", logId, errorMsg);

        } catch (Exception e) {
            log.error("[Audit] 记录失败失败: logId={}, error={}", logId, e.getMessage());
        }
    }

    /**
     * 记录用户评分
     */
    @Async("auditExecutor")
    public void logUserRating(Long logId, Integer rating) {
        try {
            jdbcTemplate.update(
                "UPDATE t_report_generation_log SET user_rating = ? WHERE id = ?",
                rating, logId
            );

            // 同时写入埋点事件
            logBizEvent("rate", null, null, null, rating, null);

        } catch (Exception e) {
            log.error("[Audit] 记录评分失败: logId={}, error={}", logId, e.getMessage());
        }
    }

    // ==================== 商业化埋点 ====================

    /**
     * 记录业务事件 (t_biz_event)
     */
    @Async("auditExecutor")
    public void logBizEvent(String eventType, Long userId, Long templateId,
            String templateCode, Object eventData, String reportLevel) {
        try {
            String eventJson = eventData != null
                ? objectMapper.writeValueAsString(eventData)
                : "{}";

            jdbcTemplate.update(
                "INSERT INTO t_biz_event " +
                "(event_type, user_id, template_id, template_code, report_level, event_data, event_time) " +
                "VALUES (?, ?, ?, ?, ?, ?, NOW())",
                eventType, userId, templateId, templateCode, reportLevel, eventJson
            );

        } catch (Exception e) {
            log.error("[Audit] 埋点失败: eventType={}, error={}", eventType, e.getMessage());
        }
    }

    /**
     * 生成事件快捷方法
     */
    public void logGenerateEvent(Long userId, Long templateId, String templateCode, String level) {
        logBizEvent("generate", userId, templateId, templateCode, null, level);
    }

    /**
     * 成功事件
     */
    public void logSuccessEvent(Long userId, Long templateId, String templateCode, String level, Integer energyCost) {
        logBizEvent("success", userId, templateId, templateCode,
            java.util.Map.of("energyCost", energyCost), level);
    }

    /**
     * 失败事件
     */
    public void logFailEvent(Long userId, Long templateId, String templateCode, String level, String error) {
        logBizEvent("fail", userId, templateId, templateCode,
            java.util.Map.of("error", error), level);
    }

    /**
     * 付费事件
     */
    public void logPurchaseEvent(Long userId, Long templateId, String templateCode, String level, Integer energyCost) {
        logBizEvent("purchase", userId, templateId, templateCode,
            java.util.Map.of("energyCost", energyCost, "level", level), level);
    }

    private static class MultiLevelRenderer {
        static String getLevelName(int level) {
            return switch (level) {
                case 1 -> "BASIC";
                case 2 -> "STANDARD";
                case 3 -> "PROFESSIONAL";
                case 4 -> "VIP";
                default -> "UNKNOWN";
            };
        }
    }
}
