package com.fkw.reportengine.appscope.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 模板 Agent 编排配置 — 对应模板表 agent_config JSON。
 *
 * <pre>
 * {
 *   "orchestrator": "generic_parallel",
 *   "agents": [
 *     {"agentCode": "sxpg_positioning", "outputKey": "positioningText", "timeoutSeconds": 45, "fallback": "MARKER"}
 *   ]
 * }
 * </pre>
 *
 * <p>v1：仅 generic_parallel 全并行；parallelGroup / condition 字段预留不生效。
 */
public class AgentConfig {

    private final String orchestrator;
    private final List<AgentSpec> agents;

    public AgentConfig(String orchestrator, List<AgentSpec> agents) {
        this.orchestrator = orchestrator;
        this.agents = agents != null ? agents : Collections.emptyList();
    }

    public String getOrchestrator() { return orchestrator; }
    public List<AgentSpec> getAgents() { return agents; }

    public boolean isEmpty() { return agents.isEmpty(); }

    /**
     * 从 agent_config JSON 解析（配置来源 v1：模板表 JSON 列）。
     * 解析失败返回 null（由调用方降级走旧逻辑）。
     */
    public static AgentConfig fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            ObjectMapper om = new ObjectMapper();
            JsonNode root = om.readTree(json);
            String orch = root.path("orchestrator").asText("generic_parallel");
            List<AgentSpec> specs = new ArrayList<>();
            for (JsonNode n : root.path("agents")) {
                specs.add(new AgentSpec(
                        n.path("agentCode").asText(),
                        n.path("outputKey").asText(),
                        n.path("timeoutSeconds").asInt(45),
                        parseFallback(n.path("fallback").asText("MARKER")),
                        n.path("parallelGroup").asInt(0),
                        n.has("condition") ? n.path("condition").asText() : null));
            }
            return new AgentConfig(orch, specs);
        } catch (Exception e) {
            return null;
        }
    }

    private static AgentSpec.Fallback parseFallback(String v) {
        if (v == null) return AgentSpec.Fallback.MARKER;
        try {
            return AgentSpec.Fallback.valueOf(v.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return AgentSpec.Fallback.MARKER;
        }
    }

    /** 便捷构造：仅供测试/简单场景 */
    public static AgentConfig of(Map<String, Object> jsonMap) {
        try {
            return fromJson(new ObjectMapper().writeValueAsString(jsonMap));
        } catch (Exception e) {
            return null;
        }
    }
}
