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
 *   "retryTimes": 1,
 *   "agents": [
 *     {"agentCode": "sxpg_positioning", "outputKey": "positioningText", "timeoutSeconds": 45, "fallback": "MARKER"}
 *   ]
 * }
 * </pre>
 *
 * <p>{@code retryTimes}：内容兜底重试次数（默认 1，即最多执行 2 轮）。
 * 每轮只重跑上一轮未成功（降级/超时）的 Agent，板块内容补全后再进入报告展示。
 *
 * <p>v1：仅 generic_parallel 全并行；parallelGroup / condition 字段预留不生效。
 */
public class AgentConfig {

    /** 重试次数上限（防配置失控无限重试） */
    public static final int MAX_RETRY_TIMES = 3;
    /** 默认重试次数（agent_config 未配置时的兜底值） */
    public static final int DEFAULT_RETRY_TIMES = 1;

    private final String orchestrator;
    private final int retryTimes;
    private final List<AgentSpec> agents;

    public AgentConfig(String orchestrator, int retryTimes, List<AgentSpec> agents) {
        this.orchestrator = orchestrator;
        this.retryTimes = retryTimes;
        this.agents = agents != null ? agents : Collections.emptyList();
    }

    public String getOrchestrator() { return orchestrator; }
    /** 兜底重试次数（0=不重试），已裁剪至 [0, MAX_RETRY_TIMES] */
    public int getRetryTimes() { return retryTimes; }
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
            int retryTimes = clampRetryTimes(root.path("retryTimes").asInt(DEFAULT_RETRY_TIMES));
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
            return new AgentConfig(orch, retryTimes, specs);
        } catch (Exception e) {
            return null;
        }
    }

    /** 裁剪重试次数至 [0, MAX_RETRY_TIMES]（防配置失控无限重试） */
    private static int clampRetryTimes(int v) {
        return Math.max(0, Math.min(MAX_RETRY_TIMES, v));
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
