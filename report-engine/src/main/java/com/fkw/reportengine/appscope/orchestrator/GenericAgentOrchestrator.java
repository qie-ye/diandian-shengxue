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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        return analyze(null, ctx, config);
    }

    public Mono<AiResult> analyze(String taskId, ReportContext ctx, AgentConfig config) {
        if (config == null || config.isEmpty()) {
            return Mono.just(AiResult.empty(new ArrayList<>()));
        }

        String templateCode = ctx.getTemplateCode();
        List<AgentSpec> specs = config.getAgents().stream()
                .filter(s -> s.getCondition() == null || s.getCondition().isBlank()) // v1：恒 true
                .toList();
        if (specs.isEmpty()) {
            return Mono.just(AiResult.empty(new ArrayList<>()));
        }

        List<Mono<AgentOutcome>> monos = new ArrayList<>();
        for (AgentSpec spec : specs) {
            monos.add(executeOne(taskId, templateCode, ctx, spec));
        }

        // Mono.zip 只订阅一次并聚合全部结果（FAIL fallback 使整体失败）
        @SuppressWarnings("unchecked")
        Mono<AiResult> zipped = Mono.zip(monos, arr -> {
            Map<String, Object> ai = new LinkedHashMap<>();
            List<AgentMeta> meta = new ArrayList<>();
            for (Object o : arr) {
                if (o instanceof AgentOutcome outcome) {
                    outcome.applyTo(ai, meta);
                }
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
            return result;
        });
        return zipped;
    }

    private Mono<AgentOutcome> executeOne(String taskId, String templateCode, ReportContext ctx, AgentSpec spec) {
        ReportAgent agent = registry.required(spec.getAgentCode());
        int timeoutSeconds = spec.getTimeoutSeconds() > 0 ? spec.getTimeoutSeconds() : 45;
        long start = System.currentTimeMillis();

        return agent.execute(ctx)
                .subscribeOn(Schedulers.boundedElastic())
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .map(ar -> AgentOutcome.ok(spec, ar.getContent(),
                        toMeta(taskId, templateCode, spec, AgentResult.Status.OK,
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
                            toMeta(taskId, templateCode, spec, status, latency, e.getMessage())));
                });
    }

    private AgentMeta toMeta(String taskId, String templateCode, AgentSpec spec,
                             AgentResult.Status status, long latency, String error) {
        AgentSpec.Fallback fb = spec.getFallback() != null ? spec.getFallback() : AgentSpec.Fallback.MARKER;
        String statusStr = switch (status) {
            case OK -> "OK";
            default -> (fb == AgentSpec.Fallback.EMPTY) ? "EMPTY" : (status == AgentResult.Status.TIMEOUT ? "TIMEOUT" : "DEGRADED");
        };
        String fallbackType = (status == AgentResult.Status.OK) ? null : fb.name();
        return new AgentMeta(taskId, templateCode, spec.getAgentCode(), 1,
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
    private record AgentOutcome(AgentSpec spec, Object content,
                                AgentResult.Status status, AgentMeta meta) {

        static AgentOutcome ok(AgentSpec spec, Object content, AgentMeta meta) {
            return new AgentOutcome(spec, content, AgentResult.Status.OK, meta);
        }

        static AgentOutcome degraded(AgentSpec spec, AgentResult.Status status, AgentMeta meta) {
            return new AgentOutcome(spec, null, status, meta);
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
