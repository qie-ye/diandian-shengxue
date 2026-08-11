package com.fkw.reportengine.config;

import com.fkw.reportengine.controller.ReportUserController.TaskStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 动态延长 visibleTimeDisplay（超时防卡壳，有上限，仅展示层）
 *
 * <p>规则：仪式感开启且状态仍在 GENERATING 且 now &gt; visibleTimeOriginal 时：
 * <ul>
 *   <li>{@code visibleTimeDisplay = now + 固定步长(2分钟)}；</li>
 *   <li>延长次数用 Redis INCR 独立 key {@code report:task:extend:{taskId}}（TTL 与任务一致 7 天），
 *       以 INCR 返回值 ≤ 2 为准——并发状态查询下的原子限次（如极端情况多顺延一次，有峰值保护不破坏单调性）；</li>
 *   <li>每次顺延写日志（taskId、原值、新值、次数）；</li>
 *   <li><b>永不回写 visibleTimeOriginal、不参与 finalize</b>。</li>
 * </ul>
 *
 * <p>延长值由调用方在 tryExtend 返回 true 后持久化到任务状态。
 */
@Slf4j
@Component
public class VisibleTimeExtender {

    private static final String EXTEND_KEY_PREFIX = "report:task:extend:";
    private static final long EXTEND_STEP_MS = 2 * 60 * 1000L;   // 每次顺延 2 分钟
    private static final long MAX_EXTENDS = 2;                   // 最多顺延 2 次
    private static final long TASK_TTL_DAYS = 7;

    private final StringRedisTemplate redisTemplate;

    public VisibleTimeExtender(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 尝试顺延 visibleTimeDisplay（直接修改入参 status 的 visibleTimeDisplay）。
     *
     * @return true=本次已顺延（调用方需持久化 status）；false=无需/已达上限
     */
    public boolean tryExtend(TaskStatus status) {
        if (status == null) return false;
        Long original = status.getVisibleTimeOriginal();
        if (original == null) return false;                       // 仪式感未开启
        if (!"GENERATING".equals(status.getStatus())) return false;
        long now = System.currentTimeMillis();
        if (now <= original) return false;                        // 未超时
        if (status.getTaskId() == null) return false;

        Long count;
        try {
            count = redisTemplate.opsForValue().increment(EXTEND_KEY_PREFIX + status.getTaskId());
            redisTemplate.expire(EXTEND_KEY_PREFIX + status.getTaskId(), Duration.ofDays(TASK_TTL_DAYS));
        } catch (Exception e) {
            log.warn("[VisibleTimeExtender] INCR失败(降级不延长): taskId={}, error={}", status.getTaskId(), e.getMessage());
            return false;
        }
        if (count == null || count > MAX_EXTENDS) {
            log.debug("[VisibleTimeExtender] 已达延长上限: taskId={}, count={}", status.getTaskId(), count);
            return false;
        }

        long oldDisplay = status.getVisibleTimeDisplay() != null ? status.getVisibleTimeDisplay() : original;
        long newDisplay = now + EXTEND_STEP_MS;
        status.setVisibleTimeDisplay(newDisplay);
        log.warn("[VisibleTimeExtender] 顺延visibleTimeDisplay: taskId={}, 原={}, 新={}, 次数={}",
            status.getTaskId(), oldDisplay, newDisplay, count);
        return true;
    }

    /** 任务完成/失败时清理延长计数（可选，防 key 堆积） */
    public void clear(String taskId) {
        try {
            redisTemplate.delete(EXTEND_KEY_PREFIX + taskId);
        } catch (Exception e) {
            log.debug("[VisibleTimeExtender] 清理失败(降级): taskId={}", taskId);
        }
    }
}
