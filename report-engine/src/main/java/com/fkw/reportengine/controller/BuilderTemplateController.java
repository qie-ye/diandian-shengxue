package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;
import com.fkw.common.ApiResponse;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.atb.AtbValidation;
import com.fkw.reportengine.atb.render.AtbPdfExporter;
import com.fkw.reportengine.atb.render.BuilderRenderService;
import com.fkw.reportengine.entity.AtbTemplate;
import com.fkw.reportengine.entity.AtbTemplateVersion;
import com.fkw.reportengine.service.AdminPermissionService;
import com.fkw.reportengine.service.AtbTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ATB 模板域接口（API 设计 §二 #2/#3/#5/#6~#15，核心五接口详设 §3.2/§3.3/§3.5）。
 *
 * <p>HTTP 语义（拍板 #8，对齐 prompt 域先例）：revision/baseVersion 冲突 → HTTP 409 结构化 body；
 * 无草稿 publish → 400；门禁失败 → HTTP 200 + 11005 + gateResults。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/builder")
@RequiredArgsConstructor
@Validated
@Tag(name = "模板编排-模板域", description = "模板树编排生命周期 + 预览 + 门禁 + 回滚")
public class BuilderTemplateController {

    private final AtbTemplateService templateService;
    private final AdminPermissionService permissionService;
    private final AtbPdfExporter atbPdfExporter;

    // ============================================================
    //  #6 新建模板
    // ============================================================

    @Operation(summary = "新建模板", description = "生成初始空树（status=0）；templateCode 唯一")
    @PostMapping("/templates")
    public ApiResponse<AtbTemplate> create(@RequestBody CreateTemplateRequest req) {
        permissionService.require("builder.save");
        return ApiResponse.success(templateService.create(req.getTemplateCode(), req.getTemplateName(), req.getCategory()));
    }

    // ============================================================
    //  #7 列表 / #8 详情 / #9 草稿
    // ============================================================

    @Operation(summary = "模板列表", description = "分页；category/status 可选过滤")
    @GetMapping("/templates/list")
    public ApiResponse<Page<AtbTemplate>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer status) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.list(category, status,
                org.springframework.data.domain.PageRequest.of(page, size)));
    }

    @Operation(summary = "模板详情", description = "主表=当前发布版")
    @GetMapping("/templates/{code}")
    public ApiResponse<AtbTemplate> detail(@PathVariable String code) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.detail(code));
    }

    @Operation(summary = "编辑器打开", description = "读草稿（无草稿回退发布版）+ revision/baseVersion")
    @GetMapping("/templates/{code}/draft")
    public ApiResponse<AtbTemplateService.DraftOpenResult> draft(@PathVariable String code) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.draft(code));
    }

    // ============================================================
    //  #2 保存 / #10 校验
    // ============================================================

    @Operation(summary = "保存模板", description = "树硬校验 11007 拒存/软错误标红可存；revision 冲突 → HTTP 409；响应含 derivedAgentConfig + validation")
    @PostMapping("/templates/save")
    public ApiResponse<AtbTemplateService.SaveResult> save(@RequestBody SaveTemplateRequest req) {
        permissionService.require("builder.save");
        return ApiResponse.success(templateService.save(
                req.getTemplateCode(), req.getName(), contentAsString(req.getContent()), req.getRevision()));
    }

    @Operation(summary = "模板校验(dry-run)", description = "不落库；AI 生成物沙盒同入口")
    @PostMapping("/templates/validate")
    public ApiResponse<AtbValidation> validate(@RequestBody SaveTemplateRequest req) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.validate(req.getTemplateCode(), contentAsString(req.getContent())));
    }

    // ============================================================
    //  页面级主题（Schema 规范 §七：树根 page.themeId 关联 t_report_theme）
    // ============================================================

    @Operation(summary = "页面主题列表", description = "t_report_theme 启用主题（id/code/name），编辑器主题下拉数据源")
    @GetMapping("/themes")
    public ApiResponse<List<Map<String, Object>>> themes() {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.listThemes());
    }

    @Operation(summary = "复制模板", description = "源模板内容（发布版+草稿）复制为新模板；新编码唯一")
    @PostMapping("/templates/{code}/copy")
    public ApiResponse<AtbTemplate> copy(@PathVariable String code, @RequestBody CopyTemplateRequest req) {
        permissionService.require("builder.save");
        return ApiResponse.success(templateService.copy(code, req.getNewCode(), req.getNewName()));
    }

    @Operation(summary = "删除模板", description = "级联清理主表/草稿/版本/引用/改动日志")
    @DeleteMapping("/templates/{code}")
    public ApiResponse<Void> delete(@PathVariable String code) {
        permissionService.require("builder.save");
        templateService.delete(code);
        return ApiResponse.success(null);
    }

    // ============================================================
    //  #3 预览
    // ============================================================

    @Operation(summary = "预览渲染", description = "content（无状态优先）/ templateCode+source=draft|published 三选一互斥；mockAgent 骨架注入")
    @PostMapping("/render/preview")
    public ApiResponse<BuilderRenderService.RenderResult> preview(@RequestBody PreviewRequest req) {
        permissionService.require("builder.view");
        boolean mockAgent = req.getMockAgent() == null || req.getMockAgent();
        return ApiResponse.success(templateService.preview(
                contentAsString(req.getContent()), req.getTemplateCode(), req.getSource(), req.getPreviewData(), mockAgent));
    }

    /**
     * ATB 模板 PDF 导出（轨1 A5 双端验收 PDF 端，G14 低成本复用）。
     * <p>与 preview 同参；渲染完整 HTML（含 ATB 基础 CSS）后经 PdfGenerator 出 PDF 下载。
     */
    @Operation(summary = "ATB 模板 PDF 导出", description = "同 preview 参数；返回 application/pdf 附件下载（双端验收 PDF 端）")
    @PostMapping("/render/export-pdf")
    public ResponseEntity<byte[]> exportPdf(@RequestBody PreviewRequest req) {
        permissionService.require("builder.view");
        boolean mockAgent = req.getMockAgent() == null || req.getMockAgent();
        BuilderRenderService.RenderResult result = templateService.preview(
                contentAsString(req.getContent()), req.getTemplateCode(), req.getSource(), req.getPreviewData(), mockAgent);
        byte[] pdf = atbPdfExporter.exportPdf(result.html());
        String fileName = (req.getTemplateCode() != null && !req.getTemplateCode().isBlank()
                ? req.getTemplateCode() : "atb_report") + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(pdf);
    }

    // ============================================================
    //  #5 发布 / #11 门禁预检 / #12 回滚 / #14 下线
    // ============================================================

    @Operation(summary = "发布模板", description = "双校验 409 / 无草稿 400 / 门禁四项 FAIL → 11005+gateResults（草稿不变）/ 成功事务+异步冒烟")
    @PostMapping("/templates/{code}/publish")
    public ApiResponse<AtbTemplateService.PublishResult> publish(@PathVariable String code,
                                                                 @RequestBody PublishTemplateRequest req) {
        permissionService.require("builder.publish");
        return ApiResponse.success(templateService.publish(code, req.getBaseVersion(), req.getRevision()));
    }

    @Operation(summary = "门禁预检", description = "dry-run 门禁报告（不落库不改状态）；与 publish 共用同一门禁方法")
    @PostMapping("/templates/{code}/publish-gate")
    public ApiResponse<AtbTemplateService.GateResult> publishGate(@PathVariable String code) {
        permissionService.require("builder.publish");
        return ApiResponse.success(templateService.publishGate(code));
    }

    @Operation(summary = "重新验证", description = "手动触发冒烟：生成新 run_id，版本行 RUNNING→终态（幂等）")
    @PostMapping("/templates/{code}/resmoke")
    public ApiResponse<String> resmoke(@PathVariable String code, @RequestBody ResmokeRequest req) {
        permissionService.require("builder.publish");
        return ApiResponse.success(templateService.resmoke(code, req.getVersion()));
    }

    @Operation(summary = "一键回滚", description = "targetVersion 缺省=最近 PASS/WARN（按自增 id 倒序）；无已验证版本 → 11006")
    @PostMapping("/templates/{code}/rollback")
    public ApiResponse<AtbTemplateService.PublishResult> rollback(@PathVariable String code,
                                                                  @RequestBody RollbackRequest req) {
        permissionService.require("builder.rollback");
        return ApiResponse.success(templateService.rollback(code, req.getTargetVersion(), req.getReason()));
    }

    @Operation(summary = "下线模板", description = "status=2 + 失效缓存")
    @PostMapping("/templates/{code}/offline")
    public ApiResponse<Void> offline(@PathVariable String code) {
        permissionService.require("builder.rollback");
        templateService.offline(code);
        return ApiResponse.success();
    }

    // ============================================================
    //  #13 版本时间线 / #15 引用清单
    // ============================================================

    @Operation(summary = "版本时间线", description = "自增 id 倒序（内部单调序），含 smoke_status/smoke_at/smoke_run_id")
    @GetMapping("/templates/{code}/versions")
    public ApiResponse<List<AtbTemplateVersion>> versions(@PathVariable String code) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.versions(code));
    }

    @Operation(summary = "模板引用清单", description = "components/agents 引用（服务端事实，前端只消费）")
    @GetMapping("/templates/{code}/references")
    public ApiResponse<Map<String, Object>> references(@PathVariable String code) {
        permissionService.require("builder.view");
        return ApiResponse.success(templateService.references(code));
    }

    // ============================================================
    //  409 冲突处理（对齐 PromptConflictException 先例）
    // ============================================================

    @ExceptionHandler(BuilderConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(BuilderConflictException e) {
        // 对齐前端 http.ts 约定：detail 放 body.data（ConflictError.detail = body.data）
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 409);
        body.put("message", e.getMessage());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("currentRevision", e.getCurrentRevision());
        detail.put("currentVersion", e.getCurrentVersion());
        detail.put("updatedBy", e.getDraftUpdatedBy());
        detail.put("updatedAt", e.getDraftUpdatedAt());
        body.put("data", detail);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    // ========== DTO ==========

    @Data
    public static class CreateTemplateRequest {
        @NotBlank
        private String templateCode;
        @NotBlank
        private String templateName;
        @NotBlank
        private String category;
    }

    @Data
    public static class CopyTemplateRequest {
        /** 新模板编码（必填，^[a-z][a-z0-9_]*$，全域唯一） */
        @NotBlank
        private String newCode;
        /** 新模板名称（缺省用源名 + "-副本"） */
        private String newName;
    }

    @Data
    public static class SaveTemplateRequest {
        @NotBlank
        private String templateCode;
        private String name;
        /** Component Tree：兼容 JSON 对象（API 设计示例形态）与字符串（前端 gjsToTree 形态） */
        private Object content;
        private Integer revision;
    }

    @Data
    public static class PreviewRequest {
        /** Component Tree：兼容 JSON 对象与字符串（同 SaveTemplateRequest.content） */
        private Object content;
        private String templateCode;
        private String source;
        private Map<String, Object> previewData;
        private Boolean mockAgent;
    }

    /** content 规范化：字符串原样；Map/List（JSON 对象形态）序列化为字符串 */
    private static String contentAsString(Object content) {
        if (content == null) return null;
        if (content instanceof String s) return s;
        try {
            return CONTENT_MAPPER.writeValueAsString(content);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "content 不是合法的模板树 JSON");
        }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper CONTENT_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    @Data
    public static class PublishTemplateRequest {
        private String baseVersion;
        private Integer revision;
    }

    @Data
    public static class RollbackRequest {
        private String targetVersion;
        private String reason;
    }

    @Data
    public static class ResmokeRequest {
        private String version;
    }
}
