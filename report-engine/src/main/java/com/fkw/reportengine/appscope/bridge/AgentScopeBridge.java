package com.fkw.reportengine.appscope.bridge;

import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.appscope.agent.AiResult;
import com.fkw.reportengine.appscope.agent.ReportContext;
import com.fkw.reportengine.appscope.builder.ReportAgentBuilder;
import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import com.fkw.reportengine.appscope.orchestrator.GenericAgentOrchestrator;
import com.fkw.reportengine.appscope.orchestrator.ZyDiagnosisOrchestrator;
import com.fkw.reportengine.appscope.output.ReportOutput;
import com.fkw.reportengine.service.TemplateService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * AgentScope Bridge — Service层与AgentScope的衔接门面
 *
 * 封装 Agent 调用细节，对外提供简洁的 Reactive API。
 * 按 sectionType 调度对应的 Agent:
 *   ai_advice   → buildFinalMatcher()  (综合推荐)
 *   ai_analysis → buildMainAgent()     (通用分析)
 *   ai_policy   → buildPolicyAnalyst() (政策研判)
 *   ai_trend    → buildTrendAnalyst()  (趋势分析)
 *   ai_summary  → buildMainAgent()     (通用摘要)
 *   ai_plan     → buildMainAgent()     (通用规划)
 *
 * 防幻觉:
 *   第二层(数据注入): 将 dataContext 注入到 UserMessage
 *   第三层(防线):    Service层 validateAiContent() 执行 JSON 校验
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
public class AgentScopeBridge {

    private final ReportAgentBuilder agentBuilder;
    private final ZyDiagnosisOrchestrator zyOrchestrator;

    @Autowired(required = false)
    private GenericAgentOrchestrator genericOrchestrator;

    @Autowired(required = false)
    private TemplateService templateService;

    @Autowired
    public AgentScopeBridge(ReportAgentBuilder agentBuilder, ZyDiagnosisOrchestrator zyOrchestrator) {
        this.agentBuilder = agentBuilder;
        this.zyOrchestrator = zyOrchestrator;
    }

    /**
     * 按 sectionType + province 调度对应Agent生成内容
     */
    public Mono<String> generateSectionContent(
            String sectionType, Long userId, Long studentId,
            Map<String, Object> dataContext, String province) {
        return generateSectionContent(null, sectionType, userId, studentId, dataContext, province, null);
    }

    public Mono<String> generateSectionContent(
            String taskId, String sectionType, Long userId, Long studentId,
            Map<String, Object> dataContext, String province, String batch) {

        ReActAgent agent = resolveAgent(sectionType, dataContext, batch);
        if (agent == null) return Mono.empty();

        // 会话隔离：以每次生成唯一的 taskId 作为 AgentScope 记忆命名空间，避免同一 userId 连续生成多份报告时
        // 会话记忆被复用/串数据（表现为报告内容错乱）。taskId 缺失时回退 sectionType+studentId，保持兼容。
        String sessionId = "rpt_" + (taskId != null ? taskId
                : (sectionType + "_" + studentId + "_" + System.currentTimeMillis())) + "_" + sectionType;
        String sessionUser = taskId != null ? taskId : String.valueOf(userId);
        String prompt = buildDataFirstPrompt(dataContext);

        return Mono.fromCallable(() -> {
            Msg result = agent.call(
                    List.of(new UserMessage(prompt)),
                    RuntimeContextFactory.create(sessionUser, sessionId)
            ).timeout(Duration.ofSeconds(25))
             .onErrorResume(e -> {
                 log.warn("[AgentScopeBridge] agent call timeout/degraded: {}", e.getMessage());
                 return null;
             })
             .block();
            return extractContent(result, sessionId);
        });
    }

    private ReActAgent resolveAgent(String sectionType, Map<String, Object> dataContext, String batch) {
        if (sectionType == null) return agentBuilder.buildByBatch("general", dataContext, batch);
        return switch (sectionType) {
            case "ai_advice"  -> agentBuilder.buildByBatch("ai_advice", dataContext, batch);
            case "ai_policy"  -> agentBuilder.buildPolicyAnalyst(dataContext);
            case "ai_trend"   -> agentBuilder.buildTrendAnalyst(dataContext);
            default           -> agentBuilder.buildByBatch(sectionType, dataContext, batch);
        };
    }

    public Mono<String> executeAiReasoning(
            Long userId, Long templateId, String templateCode,
            Integer level, Long studentId, Map<String, Object> dataContext) {
        return executeAiReasoning(null, userId, templateId, templateCode, level, studentId, dataContext);
    }

    /**
     * 执行 AI 推理（taskId 用于质量埋点 agent_execution_log 落库归因，TASK-205）。
     * <p>taskId 由 ReportGenerationService 传入；旧重载（无 taskId）兼容外部调用。
     */
    public Mono<String> executeAiReasoning(
            String taskId, Long userId, Long templateId, String templateCode,
            Integer level, Long studentId, Map<String, Object> dataContext) {
        return executeAiReasoning(taskId, userId, templateId, templateCode, level, studentId,
                dataContext, null);
    }

    /**
     * 执行 AI 推理（taskId 用于质量埋点 agent_execution_log 落库归因，TASK-205）。
     * <p>taskId 由 ReportGenerationService 传入；旧重载（无 taskId）兼容外部调用。
     * <p>{@code progress} 非空时透传给 zhiyuan 编排器，用于细分 AI 阶段进度（"卡住生成"体感优化）。
     */
    public Mono<String> executeAiReasoning(
            String taskId, Long userId, Long templateId, String templateCode,
            Integer level, Long studentId, Map<String, Object> dataContext,
            java.util.function.Consumer<Integer> progress) {

        // 配置驱动：模板配了 agent_config 则走通用编排器（升学评估等新模板）
        AgentConfig agentCfg = (templateService != null && templateCode != null)
                ? templateService.loadAgentConfig(templateCode) : null;
        if (agentCfg != null && !agentCfg.isEmpty() && genericOrchestrator != null) {
            // orchestrator 字段参与运行时决策：当前仅支持 generic_parallel，未知编排器名告警并回退旧逻辑
            String orch = agentCfg.getOrchestrator();
            if (orch == null || orch.isBlank()) {
                orch = "generic_parallel";
            }
            if (!"generic_parallel".equalsIgnoreCase(orch)) {
                log.warn("[AgentScopeBridge] 未知编排器 orchestrator={}（模板 {}），当前仅支持 generic_parallel，回退旧链路",
                        orch, templateCode);
                return generateSectionContent(taskId, "ai_analysis", userId, studentId, dataContext,
                        (String) dataContext.getOrDefault("province", null),
                        (String) dataContext.getOrDefault("batch", null));
            }
            ReportContext ctx = new ReportContext(userId, studentId, level, templateCode, dataContext);
            return genericOrchestrator.analyze(taskId, ctx, agentCfg)
                    .map(this::serializeAiResult)
                    .onErrorResume(e -> {
                        log.warn("[AgentScopeBridge] 配置化编排失败(降级为数据型报告): templateCode={}, error={}",
                                templateCode, e.getMessage());
                        return Mono.just("{}");
                    });
        }

        // D24: 志愿分析模板走 zhiyuan 编排器（无 agent_config 的旧模板兼容）
        if (templateCode != null && templateCode.startsWith("zhiyuan_")) {
            String province = (String) dataContext.getOrDefault("province", null);
            return zyOrchestrator.analyze(taskId, userId, studentId, level != null ? level : 1,
                    dataContext, province, (String) dataContext.getOrDefault("batch", null), progress);
        }

        String province = (String) dataContext.getOrDefault("province", null);
        return generateSectionContent(taskId, "ai_analysis", userId, studentId, dataContext, province,
                (String) dataContext.getOrDefault("batch", null));
    }

    /** 将 AiResult 序列化为 JSON 字符串（ai map，含 meta），注入 dataContext["ai"] */
    private String serializeAiResult(AiResult result) {
        try {
            return new ObjectMapper().writeValueAsString(result.getAi());
        } catch (Exception e) {
            log.warn("[AgentScopeBridge] AiResult 序列化失败(降级 '{}'): {}", e.getMessage());
            return "{}";
        }
    }

    private String extractContent(Msg result, String sessionId) {
        if (result != null && result.getTextContent() != null) {
            String content = result.getTextContent();
            log.info("[AgentScopeBridge] AI generation completed, length={}, sessionId={}", content.length(), sessionId);
            return content;
        }
        return null;
    }

    /**
     * 数据先行策略: 将所有采集数据注入到用户消息中
     */
    private String buildDataFirstPrompt(Map<String, Object> dataContext) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 数据上下文（以下数据已由系统采集完成，请基于此数据进行分析）\n\n");
        sb.append("```json\n");
        try {
            com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
            sb.append(om.writerWithDefaultPrettyPrinter().writeValueAsString(dataContext));
        } catch (Exception e) {
            sb.append(dataContext.toString());
        }
        sb.append("\n```\n\n");
        sb.append("请基于以上数据生成以下3个章节的JSON。严格输出合法JSON，不要markdown标记。\n");
        sb.append("{\n");
        sb.append("  \"majorSuggestions\": { \"matchAnalysis\":\"...\", \"strengthMajors\":[\"...\"], \"considerMajors\":[\"...\"], \"avoidMajors\":[\"...\"], \"employmentOutlook\":\"...\" },\n");
        sb.append("  \"parentGuide\": \"家长行动建议(200字内，含协助要点和避免事项)\",\n");
        sb.append("  \"actionPlan\": [ { \"phase\":\"出分前\", \"task\":\"...\" }, { \"phase\":\"出分后\", \"task\":\"...\" }, { \"phase\":\"填报前\", \"task\":\"...\" } ],\n");
        sb.append("  \"dataIntegrity\": \"数据完整性说明\"\n");
        sb.append("}\n");
        return sb.toString();
    }
}
