package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 切流配置管理接口（TASK-P3）— /api/admin/route-config。
 *
 * <p>读写 system_dict_data 字典（dict_type='report_route_config'，同库直连，拍板 #5 修正）。
 * <p><b>写时校验</b>：templateCode 必须存在于 t_report_template；snapshotBuilder 必须 ∈
 * {evaluate, sandbox, multi, diagnosis}；非法拒存（前端 + 服务端双层拦截）。
 * <p>只读展示灰度批次；不实现百分比灰度控件（任务卡红线）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/route-config")
@RequiredArgsConstructor
@Tag(name = "切流配置", description = "reportId → templateCode → channel 字典读写")
public class RouteConfigAdminController {

    private static final String DICT_TYPE = "report_route_config";
    private static final Set<String> SNAPSHOT_BUILDERS = Set.of("evaluate", "sandbox", "multi", "diagnosis");
    private static final Set<String> CHANNELS = Set.of("engine", "legacy");

    private final JdbcTemplate jdbcTemplate;
    private final com.fkw.reportengine.repository.TemplateRepository templateRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final com.fkw.reportengine.service.AdminPermissionService permissionService;
    private final com.fkw.reportengine.audit.AdminOperationLogService operationLogService;

    @Operation(summary = "切流配置列表", description = "system_dict_data 字典全集（reportId/templateCode/channel/snapshotBuilder）")
    @GetMapping("/list")
    public ApiResponse<List<Map<String, Object>>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT label, value, status FROM system_dict_data WHERE dict_type = ? AND deleted = 0 ORDER BY sort ASC",
                DICT_TYPE);
            for (Map<String, Object> r : rows) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("reportId", Long.valueOf(r.get("label").toString()));
                Map<String, Object> v = parseValue(r.get("value"));
                row.putAll(v);
                row.put("status", ((Number) r.get("status")).intValue());
                out.add(row);
            }
        } catch (Exception e) {
            log.warn("[RouteConfig] 列表查询失败: {}", e.getMessage());
        }
        return ApiResponse.success(out);
    }

    @Operation(summary = "新增/更新切流配置", description = "写时校验 templateCode 存在 + snapshotBuilder 枚举；非法拒存")
    @PostMapping("/save")
    public ApiResponse<Map<String, Object>> save(@RequestBody RouteConfigRequest req) {
        permissionService.require("route.save");
        if (req.getReportId() == null || req.getTemplateCode() == null || req.getTemplateCode().isBlank()) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(), "reportId 与 templateCode 必填");
        }
        if (!SNAPSHOT_BUILDERS.contains(req.getSnapshotBuilder())) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(),
                    "snapshotBuilder 非法，必须为 " + SNAPSHOT_BUILDERS);
        }
        if (!CHANNELS.contains(req.getChannel())) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(),
                    "channel 非法，必须为 " + CHANNELS);
        }
        // templateCode 存在性校验
        boolean exists = templateRepository.findByTemplateCode(req.getTemplateCode()).isPresent();
        if (!exists) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                    "templateCode 不存在: " + req.getTemplateCode());
        }

        String value = toJson(Map.of(
                "templateCode", req.getTemplateCode(),
                "channel", req.getChannel(),
                "snapshotBuilder", req.getSnapshotBuilder()));

        try {
            // upsert：存在则更新 value，否则插入
            Integer cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM system_dict_data WHERE dict_type = ? AND label = ? AND deleted = 0",
                Integer.class, DICT_TYPE, req.getReportId().toString());
            if (cnt != null && cnt > 0) {
                jdbcTemplate.update(
                    "UPDATE system_dict_data SET value = ?, updater = 'admin', update_time = NOW() WHERE dict_type = ? AND label = ? AND deleted = 0",
                    value, DICT_TYPE, req.getReportId().toString());
            } else {
                jdbcTemplate.update(
                    "INSERT INTO system_dict_data (sort, label, value, dict_type, status, creator, create_time, updater, update_time, deleted) " +
                    "VALUES ((SELECT IFNULL(MAX(sort),0)+1 FROM system_dict_data WHERE dict_type = ?), ?, ?, ?, 0, 'admin', NOW(), 'admin', NOW(), 0)",
                    DICT_TYPE, req.getReportId().toString(), value, DICT_TYPE);
            }
            log.info("[RouteConfig] 保存: reportId={}, templateCode={}, channel={}, builder={}",
                    req.getReportId(), req.getTemplateCode(), req.getChannel(), req.getSnapshotBuilder());
        } catch (Exception e) {
            log.error("[RouteConfig] 保存失败: {}", e.getMessage());
            return ApiResponse.fail(com.fkw.common.ErrorCode.INTERNAL_ERROR.getCode(), "保存失败: " + e.getMessage());
        }
        operationLogService.log("route.save", "route.save", String.valueOf(req.getReportId()),
                req.getTemplateCode() + "/" + req.getChannel());
        return ApiResponse.success(Map.of("reportId", req.getReportId(), "saved", true));
    }

    @Operation(summary = "删除切流配置", description = "软删（deleted=1）")
    @PostMapping("/delete")
    public ApiResponse<Void> delete(@RequestParam Long reportId) {
        permissionService.require("route.delete");
        try {
            jdbcTemplate.update(
                "UPDATE system_dict_data SET deleted = 1, updater = 'admin', update_time = NOW() WHERE dict_type = ? AND label = ?",
                DICT_TYPE, reportId.toString());
        } catch (Exception e) {
            log.error("[RouteConfig] 删除失败: {}", e.getMessage());
            return ApiResponse.fail(com.fkw.common.ErrorCode.INTERNAL_ERROR.getCode(), "删除失败: " + e.getMessage());
        }
        operationLogService.log("route.delete", "route.delete", String.valueOf(reportId), null);
        return ApiResponse.success();
    }

    private Map<String, Object> parseValue(Object v) {
        if (v == null) return new LinkedHashMap<>();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = objectMapper.readValue(v.toString(), Map.class);
            return m;
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return "{}";
        }
    }

    @Data
    public static class RouteConfigRequest {
        private Long reportId;
        private String templateCode;
        private String channel = "engine";
        private String snapshotBuilder;
    }
}
