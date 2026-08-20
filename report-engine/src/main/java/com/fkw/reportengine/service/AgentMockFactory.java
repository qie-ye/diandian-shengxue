package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.atb.ComponentRefDeriver;
import com.fkw.reportengine.atb.DbComponentDefinitionReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent mock 工厂 — 按模板树的 dataSource.type=agent 注入 output_schema 骨架到 ai map（putIfAbsent）。
 *
 * <p>语义（对齐 TASK-1 injectAgentConfigMock 先例）：string→占位文本 / number→0 / array→[] / object→{}；
 * 未声明 output_schema → 占位文本。preview 与冒烟共用（两次渲染职责钉死：输入同源，产物独立）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentMockFactory {

    private final DbComponentDefinitionReader definitionReader;
    private final ComponentRefDeriver componentRefDeriver = new ComponentRefDeriver();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 构建 agent mock 上下文：按树的 dataSource.type=agent 注入 output_schema 骨架到 ai map。
     * key = agentCode（对齐 outputKey=agentCode 拍板）；putIfAbsent，已存在不覆盖。
     */
    public Map<String, Object> build(String content) {
        Map<String, Object> ai = new LinkedHashMap<>();
        Map<String, String> schemas = definitionReader.agentOutputSchemas();
        for (ComponentRefDeriver.Ref r : componentRefDeriver.derive(content)) {
            String agentCode = r.agentCode();
            if (agentCode == null || agentCode.isBlank() || ai.containsKey(agentCode)) {
                continue;
            }
            ai.put(agentCode, mockBySchema(schemas.get(agentCode), agentCode));
        }
        return ai;
    }

    /** output_schema 骨架 mock */
    private Object mockBySchema(String schema, String agentCode) {
        if (schema == null || schema.isBlank()) {
            return placeholder(agentCode);
        }
        try {
            JsonNode s = MAPPER.readTree(schema);
            String type = s.path("type").asText("string");
            return switch (type) {
                case "array" -> new ArrayList<>();
                case "object" -> new LinkedHashMap<>();
                case "number" -> 0;
                case "boolean" -> false;
                default -> placeholder(agentCode);
            };
        } catch (Exception e) {
            return placeholder(agentCode);
        }
    }

    private String placeholder(String agentCode) {
        return "【智能体：" + agentCode + "】此处为该智能体生成内容（预览占位）";
    }
}
