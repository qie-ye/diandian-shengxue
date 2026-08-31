package com.fkw.reportengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 报告生成卡死兜底扫表 — 定期将「长时间未完成」的孤儿任务置为 FAILED。
 *
 * <p>背景：引擎发布/重启会中断在途生成任务，DB 行停留在 PENDING/GENERATING，
 * 且 Redis 里陈旧的"生成中"任务态仍存活，queryStatus 永远返回"生成中"，
 * 前端进度条/历史列表永久卡死（如发布期间生成被中断的升学评估报告）。
 * 本任务定期把已超过合理时限的任务标记 FAILED（DB + Redis 双写），
 * 与 {@link ReportGenerationService#queryStatus} 的懒恢复互为兜底，保证历史列表与进度不再悬挂。
 *
 * <p>判定口径（任一命中即视为卡死）：
 * <ul>
 *   <li>有 visible_time（仪式感开启）：当前时刻超过 visible_time + 15 分钟仍非终态；</li>
 *   <li>无 visible_time（完即见）：自创建起超过 60 分钟仍非终态。</li>
 * </ul>
 * 正常任务在 visible_time 之前即完成并落 SUCCESS；引擎展示层最多顺延 4 分钟，15 分钟宽限足够安全。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportStuckTaskSweeper {

    private final JdbcTemplate jdbcTemplate;
    private final ReportGenerationService reportGenerationService;

    /** 超过参考可见时刻(visible_time)后的宽限期(ms)：15 分钟 */
    private static final long VISIBLE_TIME_GRACE_MS = 15 * 60 * 1000L;
    /** 无 visible_time（完即见）时的绝对最大存活时长(ms)：60 分钟 */
    private static final long ABSOLUTE_MAX_LIFETIME_MS = 60 * 60 * 1000L;
    /** 单次扫表处理上限，防止一次清理过多对 DB 造成压力 */
    private static final int BATCH_LIMIT = 200;

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void sweepStuckTasks() {
        try {
            long now = System.currentTimeMillis();
            long visibleCutoff = now - VISIBLE_TIME_GRACE_MS;
            LocalDateTime absoluteCutoff = LocalDateTime.now().minus(ABSOLUTE_MAX_LIFETIME_MS, ChronoUnit.MILLIS);
            List<String> stuckTaskIds = jdbcTemplate.query(
                    "SELECT task_id FROM t_report_generation_log "
                            + "WHERE status IN ('PENDING','GENERATING') "
                            + "AND ((visible_time IS NOT NULL AND visible_time < ?) "
                            + "     OR (visible_time IS NULL AND created_at < ?)) "
                            + "ORDER BY created_at ASC LIMIT ?",
                    (rs, rowNum) -> rs.getString("task_id"),
                    visibleCutoff, Timestamp.valueOf(absoluteCutoff), BATCH_LIMIT);
            if (stuckTaskIds == null || stuckTaskIds.isEmpty()) {
                return;
            }
            int failed = 0;
            for (String taskId : stuckTaskIds) {
                reportGenerationService.failStuckTask(taskId, "生成超时（任务中断），请重新生成");
                failed++;
            }
            log.warn("[ReportStuckTaskSweeper] 清理卡死生成任务 {} 条: {}", failed, stuckTaskIds);
        } catch (Exception e) {
            log.warn("[ReportStuckTaskSweeper] 扫表执行失败(非致命): {}", e.getMessage());
        }
    }
}
