package com.fkw.reportengine.appscope.orchestrator;

import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.appscope.agent.AgentMeta;
import com.fkw.reportengine.appscope.agent.AgentRegistry;
import com.fkw.reportengine.appscope.agent.AgentResult;
import com.fkw.reportengine.appscope.agent.AgentSpec;
import com.fkw.reportengine.appscope.agent.AiResult;
import com.fkw.reportengine.appscope.agent.ReportAgent;
import com.fkw.reportengine.appscope.agent.ReportContext;
import com.fkw.reportengine.audit.AgentExecutionLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通用 Agent 编排器 — 配置驱动，对业务零感知（规则 1）。
 *
 * <p>只认识 {@code agentCode → ReportAgent}（经 {@link AgentRegistry}），
 * 不知道"定位解读/成绩分析"是什么业务，只按 {@link AgentConfig} 调度。
 *
 * <p>v1 行为：
 * <ul>
 *   <li>全并行（{@code Mono.when}），parallelGroup 字段预留不生效；</li>
 *   <li>每个 Agent 独立超时（{@code timeoutSeconds}，默认 45s）；</li>
 *   <li>fallback 三档：MARKER（降级标记进模板）/ EMPTY（板块隐藏）/ FAIL（整任务失败）；</li>
 *   <li>condition 字段预留，v1 恒 true（不实现表达式求值）。</li>
 * </ul>
 *
 * <p><b>内容兜底重试（报告展示前自查机制）</b>：
 * <ul>
 *   <li>配置驱动：重试次数取 {@code agent_config.retryTimes}（默认 1，即最多执行 2 轮），
 *       违规次数会被裁剪至 [0, MAX_RETRY_TIMES]；</li>
 *   <li>每轮只重跑上一轮未成功（降级/超时）的 Agent，成功后覆盖原输出，不重复扣能量豆；</li>
 *   <li>FAIL fallback 保持整任务失败语义，不参与重试；</li>
 *   <li>全部轮次后仍缺失的板块按 fallback 策略（MARKER/EMPTY）落进模板，供服务层展示前自查。</li>
 * </ul>
 *
 * <p>输出：合成 {@code ai} map（成功键→正文，MARKER 降级键→占位标记）+ {@code ai["meta"]}=AgentMeta 列表，
 * 供模板二次渲染与质量埋点（TASK-205）。
 */
@Slf4j
@Component("generic_parallel")
@RequiredArgsConstructor
public class GenericAgentOrchestrator {

    /** MARKER 降级时写入 ai map 的占位标记，模板统一显示"该板块暂未生成" */
    public static final String DEGRADED_MARKER = "__AGENT_DEGRADED__";

    private final AgentRegistry registry;

    /** 质量埋点服务（可选：单测/无 DB 场景不注入不影响编排） */
    @Autowired(required = false)
    private AgentExecutionLogService agentExecutionLogService;

    /** 供测试注入埋点服务 */
    public void setAgentExecutionLogService(AgentExecutionLogService service) {
        this.agentExecutionLogService = service;
    }

    public Mono<AiResult> analyze(ReportContext ctx, AgentConfig config) {
        return analyze(null, ctx, config, null);
    }

    /**
     * 执行配置化编排（含内容兜底重试）。
     *
     * <p>轮次语义：第 1 轮全并行跑全部 Agent；后续每轮只重跑上一轮未成功（非 OK）的 Agent，
     * 直到全部成功或达到 {@code retryTimes+1} 轮。重试不重复扣能量豆、不重复整任务。
     */
    public Mono<AiResult> analyze(String taskId, ReportContext ctx, AgentConfig config) {
        return analyze(taskId, ctx, config, null);
    }

    /**
     * 执行配置化编排（含内容兜底重试），可只跑指定 outputKey 的 Agent（用于降级板块重新生成）。
     *
     * @param onlyOutputKeys 仅跑这些 outputKey 对应的 AgentSpec；null/空=全跑
     */
    public Mono<AiResult> analyze(String taskId, ReportContext ctx, AgentConfig config,
                                   java.util.Set<String> onlyOutputKeys) {
        if (config == null || config.isEmpty()) {
            return Mono.just(AiResult.empty(new ArrayList<>()));
        }

        String templateCode = ctx.getTemplateCode();
        List<AgentSpec> specs = config.getAgents().stream()
                .filter(s -> s.getCondition() == null || s.getCondition().isBlank()) // v1：恒 true
                .filter(s -> onlyOutputKeys == null || onlyOutputKeys.isEmpty()
                        || onlyOutputKeys.contains(s.getOutputKey()))
                .toList();
        if (specs.isEmpty()) {
            return Mono.just(AiResult.empty(new ArrayList<>()));
        }

        int rounds = Math.max(1, config.getRetryTimes() + 1);
        return runRound(taskId, templateCode, ctx, specs)
                .flatMap(outcomes -> retryLoop(taskId, templateCode, ctx, specs, rounds, outcomes, 1))
                .flatMap(outcomes -> buildResult(taskId, outcomes));
    }

    /**
     * 展示前自查：给定 ai map 与配置，返回仍处于"缺失/降级"状态的 outputKey 集合。
     * <ul>
     *   <li>键缺失（EMPTY fallback 未写入 / Agent 未产出）→ 缺失；</li>
     *   <li>键值为空串 → 缺失；</li>
     *   <li>键值等于 {@link #DEGRADED_MARKER}（MARKER 降级占位）→ 降级。</li>
     * </ul>
     * 供服务层在报告展示给用户前做最终自查与埋点（不参与重试决策，重试在编排器内闭环）。
     */
    public static Set<String> collectMissingKeys(Map<String, Object> ai, AgentConfig config) {
        if (config == null || ai == null) {
            return Collections.emptySet();
        }
        Set<String> missing = new LinkedHashSet<>();
        for (AgentSpec spec : config.getAgents()) {
            Object v = ai.get(spec.getOutputKey());
            if (v == null || (v instanceof String s && (s.isBlank() || DEGRADED_MARKER.equals(s)))) {
                missing.add(spec.getOutputKey());
            }
        }
        return missing;
    }

    /** 执行一轮：全并行跑给定 Agent，收集结果（FAIL fallback 会整体失败） */
    private Mono<List<AgentOutcome>> runRound(String taskId, String templateCode,
                                              ReportContext ctx, List<AgentSpec> specs) {
        List<Mono<AgentOutcome>> monos = new ArrayList<>();
        for (AgentSpec spec : specs) {
            monos.add(executeOne(taskId, templateCode, ctx, spec));
        }
        @SuppressWarnings("unchecked")
        Mono<List<AgentOutcome>> zipped = Mono.zip(monos, arr -> {
            List<AgentOutcome> outcomes = new ArrayList<>();
            for (Object o : arr) {
                if (o instanceof AgentOutcome outcome) {
                    outcomes.add(outcome);
                }
            }
            return outcomes;
        });
        return zipped;
    }

    /**
     * 兜底重试循环：仅重跑上一轮未成功的 Agent，用新结果覆盖旧结果（meta 每 Agent 只保留最新一条）。
     *
     * @param round 当前轮次（1 基），等于 rounds 时不再重试
     */
    private Mono<List<AgentOutcome>> retryLoop(String taskId, String templateCode, ReportContext ctx,
                                               List<AgentSpec> specs, int rounds,
                                               List<AgentOutcome> outcomes, int round) {
        if (round >= rounds) {
            return Mono.just(outcomes);
        }
        List<AgentSpec> failed = specs.stream()
                .filter(s -> outcomes.stream().noneMatch(o ->
                        o.status() == AgentResult.Status.OK && s.getAgentCode().equals(o.spec().getAgentCode())))
                .toList();
        if (failed.isEmpty()) {
            return Mono.just(outcomes);
        }
        log.info("[GenericOrchestrator] 内容兜底重试 第{}轮: {} 个板块缺失/降级, 重新生成: {}",
                round + 1, failed.size(),
                failed.stream().map(AgentSpec::getOutputKey).toList());
        return runRound(taskId, templateCode, ctx, failed)
                .flatMap(newOutcomes -> {
                    List<AgentOutcome> merged = new ArrayList<>(outcomes);
                    for (AgentOutcome o : newOutcomes) {
                        merged.removeIf(m -> m.spec().getAgentCode().equals(o.spec().getAgentCode()));
                        merged.add(o);
                    }
                    return retryLoop(taskId, templateCode, ctx, specs, rounds, merged, round + 1);
                });
    }

    /** 合成最终 AiResult：ai map + meta（overall 置顶）+ 质量埋点异步落库（整任务一次） */
    private Mono<AiResult> buildResult(String taskId, List<AgentOutcome> outcomes) {
        Map<String, Object> ai = new LinkedHashMap<>();
        List<AgentMeta> meta = new ArrayList<>();
        for (AgentOutcome outcome : outcomes) {
            outcome.applyTo(ai, meta);
        }
        meta.add(0, buildOverallMeta(meta));
        ai.put("meta", meta);
        AiResult result = new AiResult(ai, meta);
        // 质量埋点：异步落库，不进主链，写库失败不影响任务
        if (agentExecutionLogService != null && meta.size() > 1) {
            try {
                agentExecutionLogService.saveAllAsync(meta);
            } catch (Exception e) {
                log.warn("[GenericOrchestrator] AgentMeta 异步落库触发失败(非致命): {}", e.getMessage());
            }
        }
        return Mono.just(result);
    }

    private Mono<AgentOutcome> executeOne(String taskId, String templateCode, ReportContext ctx, AgentSpec spec) {
        ReportAgent agent = registry.required(spec.getAgentCode());
        int timeoutSeconds = spec.getTimeoutSeconds() > 0 ? spec.getTimeoutSeconds() : 45;
        long start = System.currentTimeMillis();

        return agent.execute(ctx)
                .subscribeOn(Schedulers.boundedElastic())
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .map(ar -> AgentOutcome.ok(spec, ar.getContent(), ar.getPromptVersion(),
                        toMeta(taskId, templateCode, spec, ar.getPromptVersion(), AgentResult.Status.OK,
                                System.currentTimeMillis() - start, null)))
                .onErrorResume(e -> {
                    long latency = System.currentTimeMillis() - start;
                    AgentResult.Status status = (e instanceof java.util.concurrent.TimeoutException)
                            ? AgentResult.Status.TIMEOUT : AgentResult.Status.DEGRADED;
                    AgentSpec.Fallback fb = spec.getFallback() != null ? spec.getFallback() : AgentSpec.Fallback.MARKER;
                    if (fb == AgentSpec.Fallback.FAIL) {
                        log.warn("[GenericOrchestrator] Agent {} FAIL fallback，整任务失败: {}",
                                spec.getAgentCode(), e.getMessage());
                        return Mono.error(new IllegalStateException(
                                "Agent " + spec.getAgentCode() + " 失败: " + e.getMessage(), e));
                    }
                    return Mono.just(AgentOutcome.degraded(spec, status,
                            toMeta(taskId, templateCode, spec, 0, status, latency, e.getMessage())));
                });
    }

    private AgentMeta toMeta(String taskId, String templateCode, AgentSpec spec,
                             int promptVersion, AgentResult.Status status, long latency, String error) {
        AgentSpec.Fallback fb = spec.getFallback() != null ? spec.getFallback() : AgentSpec.Fallback.MARKER;
        String statusStr = switch (status) {
            case OK -> "OK";
            default -> (fb == AgentSpec.Fallback.EMPTY) ? "EMPTY" : (status == AgentResult.Status.TIMEOUT ? "TIMEOUT" : "DEGRADED");
        };
        String fallbackType = (status == AgentResult.Status.OK) ? null : fb.name();
        return new AgentMeta(taskId, templateCode, spec.getAgentCode(), promptVersion,
                null, statusStr, latency, 0, 0, 0, fallbackType, error);
    }

    /** 汇总一条 overall 元数据（标记整体 OK / PARTIAL / ALL_FAILED） */
    private AgentMeta buildOverallMeta(List<AgentMeta> meta) {
        boolean allOk = meta.stream().allMatch(m -> "OK".equals(m.getStatus()));
        boolean allFailed = meta.stream().allMatch(m -> !"OK".equals(m.getStatus()));
        String overall = allFailed ? "ALL_FAILED" : allOk ? "OK" : "PARTIAL";
        return new AgentMeta(null, null, "overall", 1, null, overall, 0,
                0, 0, 0, null, null);
    }

    /** 编排器内部结果载体：聚合 Agent 输出键 / 内容 / 状态 / 元数据，汇总阶段写入 ai map */
    private record AgentOutcome(AgentSpec spec, Object content, int promptVersion,
                                AgentResult.Status status, AgentMeta meta) {

        static AgentOutcome ok(AgentSpec spec, Object content, int promptVersion, AgentMeta meta) {
            return new AgentOutcome(spec, content, promptVersion, AgentResult.Status.OK, meta);
        }

        static AgentOutcome degraded(AgentSpec spec, AgentResult.Status status, AgentMeta meta) {
            return new AgentOutcome(spec, null, 0, status, meta);
        }

        void applyTo(Map<String, Object> ai, List<AgentMeta> allMeta) {
            allMeta.add(meta);
            if (status == AgentResult.Status.OK) {
                ai.put(spec.getOutputKey(), content);
                return;
            }
            // 非成功：按 fallback 策略决定写入标记或隐藏
            AgentSpec.Fallback fb = spec.getFallback() != null ? spec.getFallback() : AgentSpec.Fallback.MARKER;
            if (fb == AgentSpec.Fallback.EMPTY) {
                return; // 板块隐藏：不写入 ai map
            }
            ai.put(spec.getOutputKey(), DEGRADED_MARKER);
        }
    }
}
