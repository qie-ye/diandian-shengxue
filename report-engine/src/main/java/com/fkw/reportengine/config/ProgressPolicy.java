package com.fkw.reportengine.config;

import com.fkw.reportengine.controller.ReportUserController.TaskStatus;

/**
 * 生成进度策略（纯函数）
 *
 * <ul>
 *   <li>SUCCESS/SUCCESS_HTML_ONLY → 100</li>
 *   <li>FAILED → 保留当前进度（不推进）</li>
 *   <li>仪式感开启（visibleTimeOriginal 非空）→ 时间平滑曲线 10%~90%：
 *       rawPercent = 10 + min(80, (now−createTime)/(visibleTimeDisplay−createTime)×80)</li>
 *   <li>仪式感关闭（visibleTimeOriginal 为空）→ 直接返回流水线真实阶段进度（10/30/50/80/90/100）</li>
 * </ul>
 *
 * <p>注意：本方法返回的是"原始"进度，单调性由调用方（服务端峰值合并）保证。
 */
public final class ProgressPolicy {

    private ProgressPolicy() {
    }

    /**
     * 计算原始展示进度（0~100）。
     *
     * @param status 任务状态
     * @param now    当前时刻(ms)
     */
    public static int computeRaw(TaskStatus status, long now) {
        String st = status.getStatus();
        if ("SUCCESS".equals(st) || "SUCCESS_HTML_ONLY".equals(st)) {
            // 运营审核中：进度按"生成+审核"总时长时间曲线平滑走，封顶95（放行才到100）
            if ("PENDING".equals(status.getReviewStatus())) {
                Long start = status.getCreateTime();
                Long display = status.getVisibleTimeDisplay() != null
                        ? status.getVisibleTimeDisplay() : status.getVisibleTimeOriginal();
                if (start == null || display == null || display <= start) {
                    return 95;
                }
                double frac = Math.min(1.0, (double) (now - start) / (display - start));
                return Math.min(95, 10 + (int) (frac * 80));
            }
            return 100;
        }
        if ("FAILED".equals(st)) {
            return status.getProgressPercent() != null ? status.getProgressPercent() : 0;
        }
        // 仪式感未启用（完即见）：直接用流水线真实阶段进度
        Long original = status.getVisibleTimeOriginal();
        if (original == null) {
            return status.getProgressPercent() != null ? status.getProgressPercent() : 0;
        }
        Long start = status.getCreateTime();
        if (start == null) return 10;
        long window = (status.getVisibleTimeDisplay() != null ? status.getVisibleTimeDisplay() : original) - start;
        if (window <= 0) return 90;
        double frac = Math.min(1.0, (double) (now - start) / window);
        return 10 + (int) (frac * 80);
    }
}
