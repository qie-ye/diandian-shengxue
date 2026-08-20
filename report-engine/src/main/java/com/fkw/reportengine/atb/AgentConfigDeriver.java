package com.fkw.reportengine.atb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AgentConfig 派生器 — 树 → AgentConfig JSON（Schema 规范 §6.4 拍板）。
 *
 * <p>规则：
 * <ul>
 *   <li>outputKey 恒等于 agentCode（编排器零改动）；</li>
 *   <li>同一 agentCode 多节点合法（编排只执行一次，agents 数去重）；</li>
 *   <li>节点级 timeoutSeconds/fallback 覆盖默认值；同 agentCode 参数冲突应由
 *       {@link ComponentTreeValidator} 先行拦截（BIND_AGENT_CONFLICT 硬错误），
 *       本派生器遇冲突时取首见值并继续（防御性，不二跳）。</li>
 * </ul>
 * <p>产物结构与旧域 t_report_template.agent_config 同构，
 * {@code com.fkw.reportengine.appscope.agent.AgentConfig.fromJson} 可直接解析。
 */
public class AgentConfigDeriver {

    /** 默认超时（对齐 AgentSpec.timeoutSeconds 默认 45s） */
    static final int DEFAULT_TIMEOUT_SECONDS = 45;
    /** 默认降级策略（对齐 AgentSpec.Fallback 默认 MARKER） */
    static final String DEFAULT_FALLBACK = "MARKER";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 从模板树派生 AgentConfig JSON。
     *
     * @param contentTree Component Tree JSON 字符串
     * @return AgentConfig JSON 字符串；无 agent 绑定返回 null（agent_config 可空）
     * @throws IllegalArgumentException 树 JSON 非法（调用方按硬错误处理）
     */
    public String derive(String contentTree) {
        JsonNode root;
        try {
            root = MAPPER.readTree(contentTree);
        } catch (Exception e) {
            throw new IllegalArgumentException("模板树 JSON 解析失败: " + e.getMessage(), e);
        }
        Map<String, JsonNode> specs = new LinkedHashMap<>();
        collect(root, specs);

        if (specs.isEmpty()) {
            return null;
        }
        ObjectNode out = MAPPER.createObjectNode();
        out.put("orchestrator", "generic_parallel");
        out.put("retryTimes", 1);
        ArrayNode agents = out.putArray("agents");
        specs.values().forEach(agents::add);
        return out.toString();
    }

    /** 深度遍历收集 dataSource.type=agent 节点（同 agentCode 首见胜出） */
    private void collect(JsonNode node, Map<String, JsonNode> specs) {
        if (node == null || !node.isObject()) {
            return;
        }
        JsonNode ds = node.path("dataSource");
        if (ds.isObject() && "agent".equals(ds.path("type").asText())) {
            String agentCode = ds.path("agentCode").asText("");
            if (!agentCode.isBlank()) {
                specs.putIfAbsent(agentCode, toSpec(ds, agentCode));
            }
        }
        JsonNode children = node.path("children");
        if (children.isArray()) {
            for (JsonNode child : children) {
                collect(child, specs);
            }
        }
    }

    /** dataSource 节点 → agents[] 单项（outputKey=agentCode 拍板） */
    private JsonNode toSpec(JsonNode ds, String agentCode) {
        ObjectNode spec = MAPPER.createObjectNode();
        spec.put("agentCode", agentCode);
        spec.put("outputKey", agentCode);
        spec.put("timeoutSeconds", ds.path("timeoutSeconds").asInt(DEFAULT_TIMEOUT_SECONDS));
        spec.put("fallback", ds.path("fallback").asText(DEFAULT_FALLBACK));
        return spec;
    }
}
