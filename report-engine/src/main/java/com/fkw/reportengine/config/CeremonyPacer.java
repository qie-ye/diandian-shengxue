package com.fkw.reportengine.config;

import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * 生成仪式感「节拍器」— Reactive 链路中唯一触碰延迟的地方。
 *
 * <p>语义：<b>时间轴刻度对齐</b>（不是每段睡固定时长）。
 * 目标时刻 = computeStartMs + fraction × simulatedMs，只补齐差值（delayMs = max(0, target − now)）。
 * 这样 10/30/50/80/90/100 各节拍点叠加后总等待 ≈ simulatedMs，不会累加放大成 3.6 倍。
 *
 * <p>{@code simulatedMs=0}（未启用仪式感）时恒返回空 Mono，全链路行为与未接入时完全一致。
 *
 * <p><b>红线</b>：禁止 {@code Thread.sleep} —— reactive 链内 sleep 会阻塞 event-loop 线程，
 * 仪式感期间每个等待任务占一个线程，并发一上来整服务卡死。
 */
public final class CeremonyPacer {

    private CeremonyPacer() {
    }

    /**
     * 计算需要补齐的等待毫秒数（时间轴刻度对齐，只补差值）。
     *
     * @param computeStartMs 流水线起始时刻(ms)
     * @param simulatedMs    仪式感模拟总时长(ms)，0 表示未启用
     * @param fraction       当前应推进到的时刻比例 (0, 1]
     * @return 需等待的毫秒数；无需等待返回 0
     */
    public static long computeDelayMs(long computeStartMs, long simulatedMs, double fraction) {
        if (simulatedMs <= 0L) return 0L;
        long targetMs = computeStartMs + (long) (simulatedMs * fraction);
        return Math.max(0L, targetMs - System.currentTimeMillis());
    }

    /**
     * 响应式挂起等待 delayMs 毫秒（Mono.delay，不占线程）。
     * delayMs &lt;= 0 时立即返回空 Mono。
     */
    public static Mono<Void> delay(long delayMs) {
        if (delayMs <= 0L) return Mono.empty();
        return Mono.delay(Duration.ofMillis(delayMs)).then();
    }
}
