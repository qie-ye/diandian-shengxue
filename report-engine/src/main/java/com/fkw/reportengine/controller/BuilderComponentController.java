package com.fkw.reportengine.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fkw.common.ApiResponse;
import com.fkw.reportengine.atb.ComponentDefinitionReader;
import com.fkw.reportengine.entity.AtbComponentDefinition;
import com.fkw.reportengine.entity.AtbComponentDefinitionDraft;
import com.fkw.reportengine.entity.AtbComponentDefinitionVersion;
import com.fkw.reportengine.repository.AtbComponentChangeLogRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionDraftRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionVersionRepository;
import com.fkw.reportengine.repository.AtbComponentRefRepository;
import com.fkw.reportengine.service.AdminPermissionService;
import com.fkw.reportengine.service.ComponentDefinitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * ATB 组件域接口（API 设计 §二 #1/#16~#21）。
 *
 * <p>#1 组件栏契约（编辑器加载组件，剔 template 片段）；#16~#21 组件生命周期管理。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/builder")
@RequiredArgsConstructor
@Tag(name = "模板编排-组件域", description = "组件栏契约 + 组件定义生命周期管理")
public class BuilderComponentController {

    private static final List<String> CATEGORY_ORDER = List.of("layout", "basic", "business", "agent");

    private final ComponentDefinitionService componentService;
    private final AtbComponentDefinitionRepository definitionRepository;
    private final AtbComponentDefinitionVersionRepository versionRepository;
    private final AtbComponentDefinitionDraftRepository draftRepository;
    private final AtbComponentRefRepository refRepository;
    private final AtbComponentChangeLogRepository changeLogRepository;
    private final ComponentDefinitionReader definitionReader;
    private final AdminPermissionService permissionService;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ============================================================
    //  #1 编辑器加载组件接口
    // ============================================================

    /**
     * 组件栏契约 — 只返回 status=1（已发布）组件；payload 剔除 template 片段（拍板 #10）。
     * 分组顺序 layout→basic→business→agent，组内 componentCode 字典序（前端零排序）。
     */
    @Operation(summary = "组件栏契约", description = "已发布组件全量（剔 template 片段）；分组 layout→basic→business→agent，组内字典序")
    @GetMapping("/components")
    public ApiResponse<Map<String, Object>> components(@RequestParam(required = false) String category) {
        permissionService.require("builder.view");
        List<AtbComponentDefinition> defs;
        if (category == null || category.isBlank()) {
            defs = definitionRepository.findByStatusOrderByIdAsc(1);
        } else {
            defs = definitionRepository.findByCategoryAndStatusOrderByIdAsc(category, 1);
        }
        Map<String, List<Map<String, Object>>> groups = new java.util.LinkedHashMap<>();
        CATEGORY_ORDER.forEach(c -> groups.put(c, new ArrayList<>()));
        for (AtbComponentDefinition def : defs) {
            Map<String, Object> dto = toEditorDto(def);
            groups.computeIfAbsent(String.valueOf(dto.get("category")), k -> new ArrayList<>()).add(dto);
        }
        // 组内字典序
        groups.values().forEach(list -> list.sort(Comparator.comparing(d -> (String) d.get("componentCode"))));
        List<Map<String, Object>> groupList = new ArrayList<>();
        for (String c : CATEGORY_ORDER) {
            List<Map<String, Object>> list = groups.getOrDefault(c, List.of());
            if (list.isEmpty()) {
                continue;
            }
            groupList.add(Map.of("category", c, "name", categoryName(c), "components", list));
        }
        return ApiResponse.success(Map.of("groups", groupList));
    }

    /** 编辑器 DTO：payload 剔除 template 片段（拍板 #10）+ 冗余 version 字段 */
    static Map<String, Object> toEditorDto(AtbComponentDefinition def) {
        try {
            JsonNode payload = MAPPER.readTree(def.getPayload());
            ObjectNode node = (ObjectNode) payload.deepCopy();
            node.remove("template"); // 拍板 #10：渲染资产不下发
            Map<String, Object> dto = MAPPER.convertValue(node, Map.class);
            dto.put("version", def.getVersion());
            return dto;
        } catch (Exception e) {
            return Map.of("componentCode", def.getComponentCode(), "name", def.getName(),
                    "category", def.getCategory(), "version", def.getVersion());
        }
    }

    private String categoryName(String c) {
        return switch (c) {
            case "layout" -> "布局组件";
            case "basic" -> "基础组件";
            case "business" -> "业务组件";
            case "agent" -> "智能体组件";
            default -> c;
        };
    }

    // ============================================================
    //  #16~#21 组件生命周期管理
    // ============================================================

    /** #16 新建组件（草稿） */
    @Operation(summary = "新建组件", description = "componentCode 唯一性校验；落草稿表 revision=1")
    @PostMapping("/components/mgmt")
    public ApiResponse<Integer> create(@RequestBody SaveComponentRequest req) {
        permissionService.require("component.save");
        int revision = componentService.create(req.getComponentCode(), req.getPayload());
        return ApiResponse.success(revision);
    }

    /** #17 保存组件草稿（revision 乐观锁） */
    @Operation(summary = "保存组件草稿", description = "方言校验硬错误拒存；revision 陈旧 → HTTP 409")
    @PostMapping("/components/mgmt/{code}/save")
    public ApiResponse<Integer> save(@PathVariable String code, @RequestBody SaveComponentRequest req) {
        permissionService.require("component.save");
        int revision = componentService.save(code, req.getPayload(), req.getRevision());
        return ApiResponse.success(revision);
    }

    /** #18 读组件草稿 */
    @Operation(summary = "读组件草稿", description = "无草稿返回 404 语义 data=null")
    @GetMapping("/components/mgmt/{code}/draft")
    public ApiResponse<AtbComponentDefinitionDraft> draft(@PathVariable String code) {
        permissionService.require("component.view");
        return ApiResponse.success(draftRepository.findByComponentCode(code).orElse(null));
    }

    /** #19 组件发布（兼容门禁 + 影响半径） */
    @Operation(summary = "组件发布", description = "双校验 409 + 兼容性门禁 FAIL 拒发(11104) + 影响半径 mock render；草稿失败不变")
    @PostMapping("/components/mgmt/{code}/publish")
    public ApiResponse<ComponentDefinitionService.PublishResult> publish(@PathVariable String code,
                                                                         @RequestBody PublishComponentRequest req) {
        permissionService.require("component.publish");
        return ApiResponse.success(componentService.publish(code, req.getBaseVersion(), req.getRevision()));
    }

    /** #20 组件版本时间线 */
    @Operation(summary = "组件版本时间线", description = "自增 id 倒序（内部单调序）")
    @GetMapping("/components/mgmt/{code}/versions")
    public ApiResponse<List<AtbComponentDefinitionVersion>> versions(@PathVariable String code) {
        permissionService.require("component.view");
        return ApiResponse.success(versionRepository.findByComponentCodeOrderByIdDesc(code));
    }

    /** #21 组件影响半径（引用该组件的模板清单，服务端事实） */
    @Operation(summary = "组件影响半径", description = "引用该组件的模板 id 清单 + 计数（含草稿引用与版本引用）")
    @GetMapping("/components/mgmt/{code}/impact")
    public ApiResponse<Map<String, Object>> impact(@PathVariable String code) {
        permissionService.require("component.view");
        List<Long> templateIds = refRepository.findTemplateIdsByComponentCode(code);
        return ApiResponse.success(Map.of(
                "componentCode", code,
                "templateIds", templateIds,
                "count", templateIds.size()));
    }

    /** #补充 组件改动日志 */
    @Operation(summary = "组件改动日志", description = "审计流（SAVE/PUBLISH/ROLLBACK）")
    @GetMapping("/components/mgmt/{code}/change-logs")
    public ApiResponse<List<com.fkw.reportengine.entity.AtbComponentChangeLog>> changeLogs(@PathVariable String code) {
        permissionService.require("component.view");
        return ApiResponse.success(changeLogRepository.findByComponentCodeOrderByChangedAtDesc(code));
    }

    // ========== DTO ==========

    @Data
    public static class SaveComponentRequest {
        private String componentCode;
        private String payload;
        private Integer revision;
    }

    @Data
    public static class PublishComponentRequest {
        private String baseVersion;
        private Integer revision;
    }
}
