package com.fkw.reportengine.appscope.agent;

import reactor.core.publisher.Mono;

/**
 * 报告 Agent 接口 — 通用 Agent 资产的最小契约。
 *
 * <p>编排器（GenericAgentOrchestrator）只认识 {@code agentCode → ReportAgent}，
 * 对业务零感知（规则 1）。每个 Agent 只负责：
 * 输入 ReportContext 快照 → 拼提示词 → 调模型 → 返回结构化结果。
 *
 * <p>实现建议：
 * <ul>
 *   <li>Bean 名 = agentCode（如 {@code @Component("sxpg_positioning")}），由 AgentRegistry 自动收集；</li>
 *   <li>优先用 GenericPromptAgent 承载配置驱动的 Agent（prompt/model/输出键来自 agent_config）；</li>
 *   <li>仅需结构化解析的 Agent 可单独写类（全工程 ≤ 2 个）。</li>
 * </ul>
 */
public interface ReportAgent {

    /** Agent 唯一标识（agentCode），与 agent_config 中的 agentCode 一致 */
    String agentCode();

    /**
     * 执行 Agent 推理。
     *
     * @param ctx 只读数据快照（student/sxpg/scores）
     * @return Agent 执行结果；异常由调用方（编排器）按 fallback 策略处理
     */
    Mono<AgentResult> execute(ReportContext ctx);
}
