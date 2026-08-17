package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.entity.ReportIntervention;
import com.fkw.reportengine.service.AdminPermissionService;
import com.fkw.reportengine.service.ReportAdminService;
import com.fkw.reportengine.service.ReportInterventionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 管理端报告中心 — /api/admin/report/**（AdminAuthFilter 鉴权 + 操作级权限点）。
 *
 * <p>功能：报告记录（列表 + HTML 预览 iframe）、人工干预站内信（列表 / 待处理数 / 处理）。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/report")
@RequiredArgsConstructor
@Tag(name = "报告中心", description = "报告记录查看 + 内容兜底人工干预站内信")
public class ReportAdminController {

    private final ReportAdminService reportAdminService;
    private final ReportInterventionService interventionService;
    private final com.fkw.reportengine.service.ReportGenerationService reportGenerationService;
    private final AdminPermissionService permissionService;

    // ============ 报告记录 ============

    @Operation(summary = "报告记录列表", description = "投影查询，不含 html_content 大字段；按时间倒序")
    @GetMapping("/records")
    public ApiResponse<List<Map<String, Object>>> records(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String templateCode,
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(defaultValue = "100") int limit) {
        permissionService.require("report.view");
        return ApiResponse.success(reportAdminService.listReports(status, templateCode, reviewStatus, limit));
    }

    @Operation(summary = "待审核报告数", description = "管理端红点/角标：review_status=PENDING 的报告数")
    @GetMapping("/records/count-pending-reviews")
    public ApiResponse<Map<String, Object>> countPendingReviews() {
        permissionService.require("report.view");
        return ApiResponse.success(Map.of("count", reportAdminService.countPendingReviews()));
    }

    @Operation(summary = "运营放行报告", description = "审核中(PENDING)的报告放行 → 立即对用户可见（超时未放行会自动放行）")
    @PostMapping("/records/{taskId}/release")
    public ApiResponse<Void> release(@PathVariable String taskId) {
        permissionService.require("report.release");
        boolean ok = reportGenerationService.releaseReport(taskId, currentUsername());
        if (!ok) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "非待审核状态，无法放行: " + taskId);
        }
        return ApiResponse.success();
    }

    @Operation(summary = "报告 HTML 预览", description = "按 taskId 返回完整报告 HTML（运营 iframe 预览）")
    @GetMapping(value = "/records/{taskId}/html", produces = {MediaType.TEXT_HTML_VALUE, MediaType.APPLICATION_JSON_VALUE, "text/html;charset=UTF-8"})
    public ResponseEntity<String> reportHtml(@PathVariable String taskId) {
        permissionService.require("report.view");
        String html = reportAdminService.getHtml(taskId);
        if (html == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"code\":404,\"message\":\"报告内容不存在: " + taskId + "\"}");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("text/html;charset=UTF-8"))
                .body(html);
    }

    // ============ 人工干预站内信 ============

    @Operation(summary = "干预站内信列表", description = "按状态过滤（null=全部），PENDING 优先、时间倒序")
    @GetMapping("/interventions")
    public ApiResponse<List<ReportIntervention>> interventions(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") int limit) {
        permissionService.require("report.view");
        List<ReportIntervention> all = interventionService.list(status);
        return ApiResponse.success(all.size() > limit ? all.subList(0, limit) : all);
    }

    @Operation(summary = "待处理干预数", description = "管理端角标")
    @GetMapping("/interventions/count-pending")
    public ApiResponse<Map<String, Object>> countPending() {
        permissionService.require("report.view");
        return ApiResponse.success(Map.of("count", interventionService.countPending()));
    }

    @Operation(summary = "标记站内信已处理", description = "运营处理完成后置 RESOLVED")
    @PostMapping("/interventions/{id}/resolve")
    public ApiResponse<Void> resolve(@PathVariable Long id) {
        permissionService.require("report.resolve");
        boolean ok = interventionService.resolve(id, currentUsername());
        if (!ok) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "站内信不存在: " + id);
        }
        return ApiResponse.success();
    }

    private String currentUsername() {
        String name = com.fkw.common.security.AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    @Data
    public static class ResolveRequest {
        private String message;
    }
}
