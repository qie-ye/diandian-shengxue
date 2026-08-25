package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.service.AdminPermissionService;
import com.fkw.reportengine.service.ReportAdminService;
import com.fkw.reportengine.service.ReportGenerationService;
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

    @Operation(summary = "报告记录列表", description = "投影查询，不含 html_content 大字段；服务端分页 + 真实 total；templateKeyword 支持模板编码/中文名模糊搜索")
    @GetMapping("/records")
    public ApiResponse<Map<String, Object>> records(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String templateCode,
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String taskId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String templateKeyword) {
        permissionService.require("report.view");
        ReportAdminService.PageResult<Map<String, Object>> pr =
                reportAdminService.listReports(status, templateCode, reviewStatus, page, size, taskId, startDate, endDate, templateKeyword);
        return ApiResponse.success(Map.of("content", pr.content(), "total", pr.total()));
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

    @Operation(summary = "保存报告 HTML（人工修复降级内容）", description = "运营编辑报告 HTML 后保存，同时将关联的 PENDING 干预站内信置 RESOLVED")
    @PutMapping("/records/{taskId}/html")
    public ApiResponse<Void> updateReportHtml(@PathVariable String taskId, @RequestBody HtmlSaveRequest req) {
        permissionService.require("report.resolve");
        if (req.getHtml() == null || req.getHtml().isBlank()) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(), "HTML 内容不能为空");
        }
        boolean ok = reportAdminService.updateHtml(taskId, req.getHtml(), currentUsername());
        if (!ok) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "报告内容不存在: " + taskId);
        }
        return ApiResponse.success();
    }

    @Operation(summary = "重新生成降级板块", description = "从数据快照恢复上下文，重跑 AI 推理生成降级板块内容，整篇重渲染后写回。有 agent_config 只跑降级板块，无 agent_config 整篇重跑 AI。")
    @PostMapping("/records/{taskId}/regenerate")
    public ApiResponse<ReportGenerationService.RegenerateResult> regenerateDegraded(@PathVariable String taskId) {
        permissionService.require("report.resolve");
        ReportGenerationService.RegenerateResult result = reportGenerationService.regenerateDegraded(taskId, currentUsername());
        if (!result.isSuccess()) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(), result.getMessage());
        }
        return ApiResponse.success(result);
    }

    // ============ 人工干预站内信 ============

    @Operation(summary = "干预站内信列表", description = "按状态过滤（null=全部）+ 关键字模糊搜索（taskId/模板编码/模板中文名），数据库分页 + 真实 total")
    @GetMapping("/interventions")
    public ApiResponse<Map<String, Object>> interventions(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String keyword) {
        permissionService.require("report.view");
        org.springframework.data.domain.Page<Map<String, Object>> p = interventionService.list(status, page, size, keyword);
        return ApiResponse.success(Map.of("content", p.getContent(), "total", p.getTotalElements()));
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

    @Data
    public static class HtmlSaveRequest {
        private String html;
    }
}
