package com.fkw.reportengine.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiResponse;
import com.fkw.reportengine.atb.DbComponentDefinitionReader;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.fkw.reportengine.repository.AtbComponentRefRepository;
import com.fkw.reportengine.service.AdminPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * ATB Agent 发现接口（API 设计 §二 #4 + references）。
 *
 * <p>数据源 = t_agent_prompt 主表（与 AgentRegistry.refreshDynamic 同源）；DB 实时查询（≤10s 短缓存），
 * 新建智能体即时可见——本接口每次调用前 {@link DbComponentDefinitionReader#evictAgents()} 保证强即时。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/builder/agents")
@RequiredArgsConstructor
@Tag(name = "模板编排-Agent发现", description = "Agent 可用性事实（存在即可用）+ output_schema 契约 + 引用模板")
public class BuilderAgentController {

    private final AgentPromptRepository agentPromptRepository;
    private final AtbComponentRefRepository refRepository;
    private final DbComponentDefinitionReader definitionReader;
    private final AdminPermissionService permissionService;
    private final JdbcTemplate jdbcTemplate;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** #4 Agent 发现 — 实时查询（新建智能体即时可见），module 可选过滤 */
    @Operation(summary = "Agent发现", description = "t_agent_prompt 实时查询；outputKeys 提取；referencedByTemplates 聚合；新建智能体即时可见")
    @GetMapping
    public ApiResponse<Map<String, Object>> agents(@RequestParam(required = false) String module) {
        permissionService.require("builder.view");
        // 强即时：DB 实时查（刷新 60s 短缓存）
        definitionReader.evictAgents();

        List<AgentPrompt> prompts;
        if (module == null || module.isBlank()) {
            prompts = agentPromptRepository.findAll().stream()
                    .sorted(Comparator.comparing(AgentPrompt::getAgentCode))
                    .toList();
        } else {
            prompts = agentPromptRepository.findAll().stream()
                    .filter(p -> module.equals(p.getModule()))
                    .sorted(Comparator.comparing(AgentPrompt::getAgentCode))
                    .toList();
        }

        List<Map<String, Object>> agentList = new ArrayList<>();
        for (AgentPrompt p : prompts) {
            Map<String, Object> dto = new java.util.LinkedHashMap<>();
            dto.put("agentCode", p.getAgentCode());
            dto.put("agentName", p.getAgentName() != null ? p.getAgentName() : p.getAgentCode());
            dto.put("module", p.getModule());
            dto.put("description", p.getDescription());
            dto.put("promptVersion", p.getVersion());
            String schema = p.getOutputSchema();
            dto.put("outputSchema", schema);
            dto.put("outputKeys", outputKeys(schema));
            dto.put("referencedByTemplates", refRepository.countDistinctTemplateIdByAgentCode(p.getAgentCode()));
            agentList.add(dto);
        }
        return ApiResponse.success(Map.of("agents", agentList));
    }

    /** 配套：引用该 agent 的模板清单（服务端事实，前端只消费） */
    @Operation(summary = "Agent引用模板", description = "引用该 agent 的模板清单（template_code/name/status/version，服务端事实）")
    @GetMapping("/{agentCode}/references")
    public ApiResponse<List<Map<String, Object>>> agentReferences(@PathVariable String agentCode) {
        permissionService.require("builder.view");
        List<Long> templateIds = refRepository.findTemplateIdsByAgentCode(agentCode);
        List<Map<String, Object>> templates = new ArrayList<>();
        if (templateIds != null) {
            for (Long id : templateIds) {
                Map<String, Object> row = jdbcTemplate.query(
                        "SELECT template_code, template_name, status, version FROM t_atb_template WHERE id = ?",
                        rs -> rs.next() ? Map.of(
                                "templateId", id,
                                "templateCode", rs.getString("template_code"),
                                "templateName", rs.getString("template_name"),
                                "status", rs.getInt("status"),
                                "version", rs.getString("version")) : null,
                        id);
                if (row != null) {
                    templates.add(row);
                }
            }
        }
        return ApiResponse.success(templates);
    }

    /** output_schema 根为 object 时提取顶层属性名（编辑器绑定 path 提示）；否则空数组 */
    private List<String> outputKeys(String outputSchema) {
        if (outputSchema == null || outputSchema.isBlank()) {
            return List.of();
        }
        try {
            JsonNode schema = MAPPER.readTree(outputSchema);
            if (!"object".equals(schema.path("type").asText())) {
                return List.of();
            }
            List<String> keys = new ArrayList<>();
            schema.path("properties").fieldNames().forEachRemaining(keys::add);
            return keys;
        } catch (Exception e) {
            return List.of();
        }
    }
}
