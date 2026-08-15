package com.fkw.reportengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 报告审核超时兜底扫表 — 每 30s 将「审核中且已超截止」的 DB 记录置为 AUTO_RELEASED。
 *
 * <p>与 {@link ReportGenerationService#queryStatus} 的轮询懒判定互为兜底：用户轮询时即时放行，
 * 本任务保证长时间无人轮询时 DB 状态也不滞后（报告中心/历史列表展示准确）。
 * 用户侧可见性以 Redis 任务状态为准，懒判定负责切换。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportReviewSweeper {

    private final JdbcTemplate jdbcTemplate;

    @Scheduled(fixedDelay = 30000, initialDelay = 30000)
    public void sweepExpiredReviews() {
        try {
            long now = System.currentTimeMillis();
            int rows = jdbcTemplate.update(
                "UPDATE t_report_generation_log SET review_status='AUTO_RELEASED', updated_at=NOW() "
                        + "WHERE review_status='PENDING' AND review_until IS NOT NULL AND review_until < ?",
                now);
            if (rows > 0) {
                log.info("[ReportReviewSweeper] 审核超时自动放行 {} 条: now={}", rows, now);
            }
        } catch (Exception e) {
            log.warn("[ReportReviewSweeper] 扫表执行失败(非致命): {}", e.getMessage());
        }
    }
}
