package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.audit.ReportBizTracker;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.SectionType;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.gray.GrayWhiteListService;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.repository.SectionTypeRepository;
import com.fkw.reportengine.service.TemplateService;
import com.fkw.reportengine.variable.VariableContractService;
import com.fkw.reportengine.variable.VariableContractValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 模板管理后台接口
 *
 * 路径前缀: /api/admin/template/*
 * 功能: 模板CRUD、预览、发布/回滚、版本管理、数据源测试
 *
 * Swagger UI: http://localhost:8082/swagger-ui.html
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/template")
@RequiredArgsConstructor
@Validated
@Tag(name = "模板管理", description = "模板CRUD、灰度发布、变量分析")
public class TemplateAdminController {

    private final TemplateService templateService;
    private final VariableContractService variableContractService;
    private final TemplateRenderer templateRenderer;
    private final DataSourceAdapterRegistry adapterRegistry;
    private final GrayWhiteListService grayWhiteListService;
    private final ReportBizTracker reportBizTracker;
    private final SectionTypeRepository sectionTypeRepository;

    /**
     * 模板列表（分页）
     * GET /api/admin/template/list?page=0&size=20&category=&status=
     */
    @Operation(summary = "模板列表分页查询", description = "支持按分类和状态筛选")
    @GetMapping("/list")
    public ApiResponse<Page<ReportTemplate>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer status) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.success(templateService.listTemplates(category, status, pageable));
    }

    /**
     * 模板详情
     * GET /api/admin/template/{id}
     */
    @Operation(summary = "模板详情", description = "根据ID查询模板详情（带三级缓存）")
    @GetMapping("/{id}")
    public ApiResponse<ReportTemplate> detail(@Parameter(description = "模板ID") @PathVariable Long id) {
        return ApiResponse.success(templateService.findById(id));
    }

    /**
     * 模板章节列表
     * GET /api/admin/template/{id}/sections
     */
    @Operation(summary = "模板章节列表", description = "查询模板的所有章节")
    @GetMapping("/{id}/sections")
    public ApiResponse<List<TemplateSection>> sections(@Parameter(description = "模板ID") @PathVariable Long id) {
        return ApiResponse.success(templateService.findSections(id));
    }

    /**
     * 保存模板（含自动变量校验）
     * POST /api/admin/template/save
     */
    @Operation(summary = "保存模板", description = "含SQL安全校验+变量契约AST校验")
    @PostMapping("/save")
    public ApiResponse<ReportTemplate> save(@Valid @RequestBody ReportTemplate template) {
        return ApiResponse.success(templateService.saveTemplate(template));
    }

    /**
     * 保存模板章节
     * POST /api/admin/template/{id}/sections
     */
    @Operation(summary = "保存模板章节", description = "先删除旧章节，再保存新章节")
    @PostMapping("/{id}/sections")
    public ApiResponse<Void> saveSections(@Parameter(description = "模板ID") @PathVariable Long id, @RequestBody List<TemplateSection> sections) {
        templateService.saveSections(id, sections);
        return ApiResponse.success();
    }

    /**
     * 预览模板（用测试数据渲染HTML）
     * POST /api/admin/template/preview
     */
    @Operation(summary = "模板预览", description = "用测试数据渲染HTML预览")
    @PostMapping("/preview")
    public ApiResponse<String> preview(@RequestBody PreviewRequest request) {
        ReportTemplate template = templateService.findById(request.getTemplateId());
        Map<String, Object> data = request.getPreviewData() != null ? request.getPreviewData() : Map.of();
        try {
            String rendered = templateRenderer.render(
                template.getTemplateCode(), template.getHtmlContent(), data);
            return ApiResponse.success(rendered);
        } catch (Exception e) {
            log.warn("预览渲染失败: {}", e.getMessage());
            return ApiResponse.success(template.getHtmlContent());
        }
    }

    /**
     * 模板版本历史
     * GET /api/admin/template/versions?templateId=
     */
    @Operation(summary = "版本历史", description = "查询模板的所有发布版本")
    @GetMapping("/versions")
    public ApiResponse<List<Map<String, Object>>> versions(@RequestParam Long templateId) {
        ReportTemplate template = templateService.findById(templateId);
        String versions = template.getPublishedVersions();
        if (versions == null || versions.isEmpty()) {
            return ApiResponse.success(List.of());
        }
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> versionList = new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(versions, List.class);
            return ApiResponse.success(versionList);
        } catch (Exception e) {
            return ApiResponse.success(List.of());
        }
    }

    /**
     * 数据源连接测试
     * POST /api/admin/template/datasource/test
     */
    @Operation(summary = "数据源测试", description = "测试数据源配置是否可用")
    @PostMapping("/datasource/test")
    public ApiResponse<DataSourceTestResult> testDataSource(@RequestBody DataSourceTestRequest request) {
        DataSourceTestResult result = new DataSourceTestResult();
        try {
            var adapter = adapterRegistry.resolve(request.getType());
            Map<String, Object> testResult = adapter.fetch(request.getConfig(), request.getParams() != null ? request.getParams() : Map.of()).block();
            result.setSuccess(true);
            result.setResultKeys(testResult.keySet().stream().toList());
        } catch (Exception e) {
            result.setSuccess(false);
            result.setError(e.getMessage());
        }
        return ApiResponse.success(result);
    }

    /**
     * 发布模板（支持灰度比例）
     * POST /api/admin/template/publish
     */
    @Operation(summary = "发布模板", description = "支持version_gray+agent_gray双维度灰度")
    @PostMapping("/publish")
    public ApiResponse<Void> publish(@Valid @RequestBody PublishRequest request) {
        templateService.publishTemplate(
            request.getTemplateId(),
            request.getVersionGrayPercent(),
            request.getAgentGrayPercent()
        );
        return ApiResponse.success();
    }

    /**
     * 一键回滚
     * POST /api/admin/template/rollback
     */
    @Operation(summary = "一键回滚", description = "灰度比例归零，状态回到已发布")
    @PostMapping("/rollback")
    public ApiResponse<Void> rollback(@RequestBody RollbackRequest request) {
        templateService.rollbackTemplate(request.getTemplateId());
        return ApiResponse.success();
    }

    /**
     * 下线模板
     * POST /api/admin/template/{id}/offline
     */
    @Operation(summary = "下线模板", description = "模板状态改为已下线(3)，并清除缓存")
    @PostMapping("/{id}/offline")
    public ApiResponse<Void> offline(@Parameter(description = "模板ID") @PathVariable Long id) {
        templateService.offlineTemplate(id);
        return ApiResponse.success();
    }

    @Operation(summary = "删除模板", description = "物理删除模板及关联章节")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@Parameter(description = "模板ID") @PathVariable Long id) {
        templateService.deleteTemplate(id);
        return ApiResponse.success();
    }

    /**
     * 变量契约分析 - 获取模板的完整变量分析报告
     * GET /api/admin/template/{id}/variables
     */
    @Operation(summary = "变量契约分析", description = "AST提取+类型推断+数据源交叉校验报告")
    @GetMapping("/{id}/variables")
    public ApiResponse<VariableContractService.TemplateVariableReport> analyzeVariables(@Parameter(description = "模板ID") @PathVariable Long id) {
        ReportTemplate template = templateService.findById(id);
        VariableContractService.TemplateVariableReport report = variableContractService.analyzeTemplate(template);
        return ApiResponse.success(report);
    }

    /**
     * 变量契约校验 - 仅执行校验不保存
     * POST /api/admin/template/validate-variables
     */
    @Operation(summary = "变量契约校验(不保存)", description = "仅执行AST提取和校验，不保存模板")
    @PostMapping("/validate-variables")
    public ApiResponse<VariableContractValidator.ValidationReport> validateVariables(
            @RequestBody ValidateVariablesRequest request) {
        ReportTemplate template = new ReportTemplate();
        template.setTemplateCode(request.getTemplateCode());
        template.setTemplateName(request.getName());
        template.setHtmlContent(request.getTemplateHtml());
        template.setDataSourceConfig(request.getDataSourceConfig());
        VariableContractValidator.ValidationReport report = variableContractService.validateOnSave(template);
        return ApiResponse.success(report);
    }

    /**
     * 章节变量分析
     * GET /api/admin/template/{id}/section-variables
     */
    @Operation(summary = "章节变量分析", description = "分析每个章节的变量依赖")
    @GetMapping("/{id}/section-variables")
    public ApiResponse<List<VariableContractService.SectionVariableReport>> analyzeSectionVariables(@Parameter(description = "模板ID") @PathVariable Long id) {
        List<VariableContractService.SectionVariableReport> reports = variableContractService.analyzeSections(id);
        return ApiResponse.success(reports);
    }

    // ========== 编辑器辅助 ==========

    @Operation(summary = "Section类型列表", description = "返回可用Section Type供编辑器选择")
    @GetMapping("/section-types")
    public ApiResponse<List<SectionType>> getSectionTypes() {
        return ApiResponse.success(sectionTypeRepository.findAll());
    }

    // ========== 白名单管理 ==========

    /**
     * 添加用户到白名单
     * POST /api/admin/template/whitelist/add
     */
    @Operation(summary = "添加白名单", description = "单个用户添加到灰度白名单(VERSION/AGENT双维度)")
    @PostMapping("/whitelist/add")
    public ApiResponse<Void> addToWhiteList(@Valid @RequestBody WhiteListRequest request) {
        grayWhiteListService.addToWhiteList(request.getTemplateCode(), request.getUserId(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 从白名单移除用户
     * POST /api/admin/template/whitelist/remove
     */
    @Operation(summary = "移除白名单", description = "单个用户从灰度白名单移除")
    @PostMapping("/whitelist/remove")
    public ApiResponse<Void> removeFromWhiteList(@Valid @RequestBody WhiteListRequest request) {
        grayWhiteListService.removeFromWhiteList(request.getTemplateCode(), request.getUserId(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 批量添加白名单
     * POST /api/admin/template/whitelist/batch
     */
    @Operation(summary = "批量添加白名单", description = "批量添加用户到灰度白名单")
    @PostMapping("/whitelist/batch")
    public ApiResponse<Void> batchAddToWhiteList(@Valid @RequestBody BatchWhiteListRequest request) {
        grayWhiteListService.addBatch(request.getTemplateCode(), request.getUserIds(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 查询白名单列表
     * GET /api/admin/template/whitelist/list?templateCode=&dimension=
     */
    @Operation(summary = "白名单列表", description = "查询灰度白名单用户列表及人数")
    @GetMapping("/whitelist/list")
    public ApiResponse<WhiteListResponse> getWhiteList(
            @RequestParam @NotBlank String templateCode,
            @RequestParam(defaultValue = "VERSION") String dimension) {
        Set<Long> userIds = grayWhiteListService.getWhiteList(templateCode, dimension);
        Long size = grayWhiteListService.getWhiteListSize(templateCode, dimension);
        return ApiResponse.success(new WhiteListResponse(userIds, size));
    }

    // ========== 运营看板 ==========

    /**
     * 转化漏斗
     * GET /api/admin/template/funnel?startDate=2026-07-01&endDate=2026-07-15
     */
    @Operation(summary = "转化漏斗", description = "generate→success→purchase转化漏斗")
    @GetMapping("/funnel")
    public ApiResponse<ReportBizTracker.FunnelData> funnel(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        return ApiResponse.success(reportBizTracker.getFunnel(startDate, endDate));
    }

    /**
     * 日生成量统计
     * GET /api/admin/template/daily-stats?startDate=2026-07-01&endDate=2026-07-15
     */
    @Operation(summary = "每日统计", description = "日生成量/成功率/付费量")
    @GetMapping("/daily-stats")
    public ApiResponse<List<ReportBizTracker.DailyStats>> dailyStats(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        return ApiResponse.success(reportBizTracker.getDailyStats(startDate, endDate));
    }

    /**
     * 热门模板 TOP10
     * GET /api/admin/template/top-templates?startDate=2026-07-01&endDate=2026-07-15&limit=10
     */
    @Operation(summary = "热门模板TOP10", description = "按生成量排名")
    @GetMapping("/top-templates")
    public ApiResponse<List<ReportBizTracker.TemplateRank>> topTemplates(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return ApiResponse.success(reportBizTracker.getTopTemplates(startDate, endDate, limit));
    }

    // ========== 请求DTO ==========

    @Data
    public static class PreviewRequest {
        private Long templateId;
        private Map<String, Object> previewData;
    }

    @Data
    public static class PublishRequest {
        private Long templateId;
        @Min(0) @Max(100)
        private Integer versionGrayPercent = 100;
        @Min(0) @Max(100)
        private Integer agentGrayPercent = 0;
    }

    @Data
    public static class RollbackRequest {
        private Long templateId;
    }

    @Data
    public static class ValidateVariablesRequest {
        private String templateCode;
        private String name;
        private String templateHtml;
        private String dataSourceConfig;
    }

    @Data
    public static class DataSourceTestRequest {
        private String type;
        private Map<String, Object> config;
        private Map<String, Object> params;
    }

    @Data
    public static class DataSourceTestResult {
        private boolean success;
        private List<String> resultKeys;
        private String error;
    }

    @Data
    public static class WhiteListRequest {
        @NotBlank
        private String templateCode;
        @NotNull
        private Long userId;
        @NotBlank
        private String dimension;
    }

    @Data
    public static class BatchWhiteListRequest {
        @NotBlank
        private String templateCode;
        @NotNull
        private Set<Long> userIds;
        @NotBlank
        private String dimension;
    }

    @Data
    public static class WhiteListResponse {
        private Set<Long> userIds;
        private Long total;

        public WhiteListResponse(Set<Long> userIds, Long total) {
            this.userIds = userIds;
            this.total = total;
        }
    }
}
