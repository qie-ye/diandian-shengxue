package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.audit.ReportBizTracker;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.SectionType;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.entity.TemplateVersion;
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
    @Operation(summary = "模板预览", description = "用测试数据渲染HTML预览，支持传入htmlContent做无状态预览")
    @PostMapping("/preview")
    public ApiResponse<String> preview(@RequestBody PreviewRequest request) {
        String templateCode;
        String templateSource;
        if (request.getHtmlContent() != null && !request.getHtmlContent().isBlank()) {
            // 无状态预览：直接渲染传入的源码，无需先保存
            templateCode = "stateless_preview";
            templateSource = request.getHtmlContent();
        } else {
            ReportTemplate template = templateService.findById(request.getTemplateId());
            templateCode = template.getTemplateCode();
            templateSource = template.getHtmlContent();
        }
        Map<String, Object> data = request.getPreviewData() != null
                ? request.getPreviewData()
                : buildDefaultPreviewData(templateCode);
        try {
            String rendered = templateRenderer.render(
                templateCode, templateSource, data);
            return ApiResponse.success(rendered);
        } catch (Exception e) {
            log.warn("预览渲染失败: {}", e.getMessage(), e);
            return ApiResponse.success("RENDER_ERROR: " + e.getMessage() + "\n\n" + templateSource);
        }
    }

    /**
     * 默认预览数据 — 让模板在无真实数据时也能渲染出基本结构
     */
    private Map<String, Object> buildDefaultPreviewData(String templateCode) {
        Map<String, Object> data = new java.util.HashMap<>();
        data.put("reportTitle", "预览报告");
        data.put("studentId", 1L);
        data.put("userId", 1L);
        data.put("level", 1);
        data.put("province", "广东");
        data.put("batch", "本科批");
        data.put("subjectType", "物理类");

        Map<String, Object> student = new java.util.LinkedHashMap<>();
        student.put("studentId", 1L);
        student.put("name", "预览学生");
        student.put("province", "广东");
        student.put("totalScore", 600);
        student.put("rank", 25000);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "预览中学");
        data.put("student", student);

        data.put("scores", java.util.List.of());
        data.put("aspirations", java.util.List.of());
        data.put("salaryTrendList", java.util.List.of());
        data.put("employmentByMajor", java.util.List.of());
        data.put("admissionTrendList", java.util.List.of());
        data.put("industryDistributionList", java.util.List.of());
        data.put("suitablePositions", java.util.List.of());
        data.put("requiredSubjects", java.util.List.of());
        data.put("majorList", java.util.List.of());

        // E1 专用: AI 输出 mock (meta OK 状态, 让 12 卡片全部渲染)
        if ("zhiyuan_E1".equals(templateCode) || "zhiyuan_E2".equals(templateCode)) {
            data.put("ai", buildMockAiOutput());
            data.put("batchRule", java.util.Map.of(
                "province", "广东", "batch", "本科批",
                "admissionRule", "院校专业组平行志愿投档模式",
                "volunteerCount", 45, "adjustmentRule", "服从调剂"));
            data.put("totalCandidates", java.util.Map.of(
                "province", "广东", "subjectType", "物理类",
                "totalCandidates", 350000, "year", 2024));

            // 图表数据 (3 专业薪酬趋势)
            data.put("salaryTrendList", java.util.List.of(
                java.util.Map.of("majorName", "计算机类", "entryLevelSalary", "8000元/月",
                    "salaryAfter2Year", "12000元/月", "salaryAfter5Years", "20000元/月",
                    "dataSource", "2024年全国高校毕业生薪酬指数报告"),
                java.util.Map.of("majorName", "电子信息类", "entryLevelSalary", "7000元/月",
                    "salaryAfter2Year", "10000元/月", "salaryAfter5Years", "15000元/月",
                    "dataSource", "2024年全国高校毕业生薪酬指数报告"),
                java.util.Map.of("majorName", "临床医学", "entryLevelSalary", "10000元/月",
                    "salaryAfter2Year", "18000元/月", "salaryAfter5Years", "25000元/月",
                    "dataSource", "2024年全国高校毕业生薪酬指数报告")));

            data.put("employmentByMajor", java.util.List.of(
                java.util.Map.of("majorName", "计算机类", "employmentRate", 95, "demandGrowth", 45),
                java.util.Map.of("majorName", "电子信息类", "employmentRate", 92, "demandGrowth", 30),
                java.util.Map.of("majorName", "临床医学", "employmentRate", 98, "demandGrowth", 15)));

            data.put("admissionTrendList", java.util.List.of(
                java.util.Map.of("universityName", "中山大学", "rankTrends", java.util.List.of(
                    java.util.Map.of("year", 2024, "rank", 18000),
                    java.util.Map.of("year", 2023, "rank", 19000),
                    java.util.Map.of("year", 2022, "rank", 20000)),
                    "analysis", "近三年录取位次持续上升，竞争加剧"),
                java.util.Map.of("universityName", "华南理工大学", "rankTrends", java.util.List.of(
                    java.util.Map.of("year", 2024, "rank", 21000),
                    java.util.Map.of("year", 2023, "rank", 22000),
                    java.util.Map.of("year", 2022, "rank", 23000)),
                    "analysis", "近三年录取位次稳定"),
                java.util.Map.of("universityName", "深圳大学", "rankTrends", java.util.List.of(
                    java.util.Map.of("year", 2024, "rank", 22000),
                    java.util.Map.of("year", 2023, "rank", 23500),
                    java.util.Map.of("year", 2022, "rank", 24000)),
                    "analysis", "近三年录取位次小幅上升")));

            data.put("industryDistributionList", java.util.List.of(
                java.util.Map.of("industryName", "互联网/IT", "proportion", 35),
                java.util.Map.of("industryName", "金融科技", "proportion", 20),
                java.util.Map.of("industryName", "智能制造", "proportion", 15)));

            data.put("suitablePositions", java.util.List.of(
                java.util.Map.of("positionName", "软件工程师", "feature", "需求量大"),
                java.util.Map.of("positionName", "AI算法工程师", "feature", "薪资领先"),
                java.util.Map.of("positionName", "数据分析师", "feature", "跨行业适用"),
                java.util.Map.of("positionName", "嵌入式工程师", "feature", "稳定性强")));

            data.put("requiredSubjects", java.util.List.of(
                java.util.Map.of("majorName", "计算机科学与技术", "requiredSubjects", "物理", "subjectType", "物理类"),
                java.util.Map.of("majorName", "临床医学", "requiredSubjects", "物理+化学", "subjectType", "物理类")));

            data.put("majorList", java.util.List.of("计算机科学与技术", "软件工程", "人工智能", "电子信息工程", "临床医学"));

            // 志愿表 (fallback 用)
            data.put("aspirations", java.util.List.of(
                java.util.Map.of("universityName", "中山大学", "universityCode", "101", "cwbType", "冲", "majors", "计算机类,软件工程", "isAdjust", true),
                java.util.Map.of("universityName", "华南理工大学", "universityCode", "102", "cwbType", "冲", "majors", "自动化,电子信息类", "isAdjust", true),
                java.util.Map.of("universityName", "深圳大学", "universityCode", "201", "cwbType", "稳", "majors", "计算机科学与技术", "isAdjust", true)));
        }

        return data;
    }

    /**
     * E1 预览用 mock AI 输出 — 12 卡片全部 OK 状态
     */
    private Map<String, Object> buildMockAiOutput() {
        Map<String, Object> ai = new java.util.LinkedHashMap<>();
        ai.put("overallEvaluation", "该生志愿表整体结构清晰，冲稳保梯度基本合理，专业方向聚焦。");

        Map<String, Object> rc = new java.util.LinkedHashMap<>();
        rc.put("subjectMatch", "匹配，选科覆盖目标专业选考要求");
        rc.put("tierReasonable", "合理，冲稳保梯度清晰");
        rc.put("lackSafeVolunteer", "安全，保底志愿覆盖充分");
        rc.put("noAdjustmentSelected", "已勾选，降低退档风险");
        rc.put("majorFocused", "聚焦，专业方向明确");
        rc.put("tooConcentratedRegion", "分散，院校地域分布合理");
        rc.put("detail", "志愿表整体质量较好，建议保持现有结构。");
        ai.put("rationalityCheck", rc);

        ai.put("batchInfo", java.util.Map.of("suggestion", "建议保持冲稳保梯度，充分利用平行志愿名额。"));

        ai.put("scoreRankAnalysis", java.util.Map.of(
            "levelEvaluation", "该生在全省物理类考生中处于中上水平，可冲击省内985/211院校。",
            "defeatedRate", "85%"));

        ai.put("majorEmploymentAnalysis", "计算机类专业就业前景持续看好，数字化转型加速，IT行业对技术人才需求旺盛。\n\n电子信息类专业在智能制造、新能源领域有广阔发展空间。\n\n临床医学属于长线投资型专业，职业稳定性极高。");

        ai.put("employmentTrend", java.util.Map.of("overallTrend", "整体呈现向AI及大模型方向倾斜的趋势"));

        ai.put("admissionTrendList", java.util.List.of(
            java.util.Map.of("universityName", "中山大学", "rankTrends", java.util.List.of(
                java.util.Map.of("year", 2024, "rank", 18000),
                java.util.Map.of("year", 2023, "rank", 19000),
                java.util.Map.of("year", 2022, "rank", 20000)),
                "analysis", "近三年录取位次持续上升，竞争加剧"),
            java.util.Map.of("universityName", "华南理工大学", "rankTrends", java.util.List.of(
                java.util.Map.of("year", 2024, "rank", 21000),
                java.util.Map.of("year", 2023, "rank", 22000),
                java.util.Map.of("year", 2022, "rank", 23000)),
                "analysis", "近三年录取位次稳定"),
            java.util.Map.of("universityName", "深圳大学", "rankTrends", java.util.List.of(
                java.util.Map.of("year", 2024, "rank", 22000),
                java.util.Map.of("year", 2023, "rank", 23500),
                java.util.Map.of("year", 2022, "rank", 24000)),
                "analysis", "近三年录取位次小幅上升")));

        ai.put("recommendedVolunteer", java.util.Map.of(
            "volunteerCode", "201", "universityName", "深圳大学",
            "majorName", "计算机科学与技术", "admissionRate", 0.72,
            "comment", "深圳大学计算机学科发展迅速，录取概率较高，是性价比较高的选择。"));

        ai.put("conclusionAdvice", java.util.Map.of(
            "overallSummary", "综合来看，志愿表填报策略合理，冲稳保梯度清晰，专业方向明确。",
            "suggestions", "保持现有冲稳保梯度结构;适当增加1-2所省外院校分散地域风险;重点关注招生计划变动"));

        // Meta 状态 (全部 OK, 让 12 卡片全部渲染)
        Map<String, String> meta = new java.util.LinkedHashMap<>();
        meta.put("rationality", "OK");
        meta.put("employment", "OK");
        meta.put("recommend", "OK");
        meta.put("overall", "OK");
        ai.put("meta", meta);

        ai.put("fallback", new java.util.LinkedHashMap<>());

        return ai;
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

    @Operation(summary = "版本历史(新)", description = "查询模板的所有保存版本快照")
    @GetMapping("/{id}/version-history")
    public ApiResponse<List<TemplateVersion>> versionHistory(@Parameter(description = "模板ID") @PathVariable Long id) {
        return ApiResponse.success(templateService.getVersionHistory(id));
    }

    @Operation(summary = "恢复版本", description = "恢复到指定版本快照")
    @PostMapping("/{id}/restore/{versionId}")
    public ApiResponse<ReportTemplate> restoreVersion(@Parameter(description = "模板ID") @PathVariable Long id,
            @Parameter(description = "版本快照ID") @PathVariable Long versionId) {
        ReportTemplate restored = templateService.restoreVersion(versionId);
        if (!restored.getId().equals(id)) {
            throw new com.fkw.common.ApiException(com.fkw.common.ErrorCode.TEMPLATE_VERSION_NOT_FOUND,
                "版本快照不属于该模板");
        }
        return ApiResponse.success(restored);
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

    /**
     * 变量目录（阶段三：后端动态数据）
     * GET /api/admin/template/{id}/variable-catalog
     */
    @Operation(summary = "变量目录", description = "返回中文变量目录供编辑器动态拉取，失败时前端降级到静态数据")
    @GetMapping("/{id}/variable-catalog")
    public ApiResponse<VariableContractService.VariableCatalogResponse> variableCatalog(
            @Parameter(description = "模板ID") @PathVariable Long id) {
        VariableContractService.VariableCatalogResponse catalog = variableContractService.resolveCatalog(id);
        return ApiResponse.success(catalog);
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
        /** 可选：直接传入模板源码做无状态渲染（无需先保存），优先于 templateId */
        private String htmlContent;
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
