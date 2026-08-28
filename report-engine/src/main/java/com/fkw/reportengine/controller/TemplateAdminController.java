package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;
import com.fkw.common.ApiResponse;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.audit.ReportBizTracker;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.SectionType;
import com.fkw.reportengine.entity.TemplateChangeLog;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.entity.TemplateVersion;
import com.fkw.reportengine.gray.GrayWhiteListService;
import com.fkw.reportengine.render.PdfQualityChecker;
import com.fkw.reportengine.render.PdfRenderOptions;
import com.fkw.reportengine.render.PdfRenderer;
import com.fkw.reportengine.render.PdfRendererRegistry;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.repository.SectionTypeRepository;
import com.fkw.reportengine.repository.TemplateChangeLogRepository;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
 * 模板管理后台接口。
 *
 * <p>路径前缀 {@code /api/admin/template/*}，面向运营/管理员使用，覆盖模板全生命周期管理。
 *
 * <h3>功能模块</h3>
 * <ul>
 *   <li><b>模板 CRUD</b> — 列表查询、详情、保存、删除</li>
 *   <li><b>章节管理</b> — 章节列表、保存章节、章节变量分析</li>
 *   <li><b>预览与发布</b> — 模板预览（含无状态预览）、灰度发布、一键回滚、下线</li>
 *   <li><b>版本管理</b> — 版本历史、版本恢复</li>
 *   <li><b>变量契约</b> — AST 分析、变量校验、变量目录</li>
 *   <li><b>数据源</b> — 数据源连接测试</li>
 *   <li><b>白名单</b> — VERSION/AGENT 双维度灰度白名单管理</li>
 *   <li><b>运营看板</b> — 转化漏斗、每日统计、热门模板 TOP10</li>
 * </ul>
 *
 * @see ReportUserController 用户端报告接口
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/template")
@RequiredArgsConstructor
@Validated
@Tag(name = "模板管理", description = "模板CRUD、灰度发布、变量分析")
public class TemplateAdminController {

    /** 模板业务服务 */
    private final TemplateService templateService;
    /** 变量契约分析服务 */
    private final VariableContractService variableContractService;
    /** 模板渲染引擎 */
    private final TemplateRenderer templateRenderer;
    /** PDF 渲染器注册表（引擎由模板 pdf_engine 配置驱动；TASK-PDF-08 预览用） */
    private final PdfRendererRegistry pdfRendererRegistry;
    /** PDF 质量检测（预览出 PDF 前校验，禁空 PDF） */
    private final PdfQualityChecker pdfQualityChecker;
    /** 数据源适配器注册表 */
    private final DataSourceAdapterRegistry adapterRegistry;
    /** 灰度白名单服务 */
    private final GrayWhiteListService grayWhiteListService;
    /** 商业化埋点追踪服务 */
    private final ReportBizTracker reportBizTracker;
    /** SectionType 数据访问 */
    private final SectionTypeRepository sectionTypeRepository;
    /** 模板改动日志数据访问 */
    private final TemplateChangeLogRepository templateChangeLogRepository;
    /** 权限校验（V39 RBAC） */
    private final com.fkw.reportengine.service.AdminPermissionService permissionService;
    /** 统一操作日志 */
    private final com.fkw.reportengine.audit.AdminOperationLogService operationLogService;
    /** 智能体提示词库（预览 agent mock 注入查中文名；可空，缺库时回退 agentCode） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fkw.reportengine.repository.AgentPromptRepository agentPromptRepository;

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
        permissionService.require("template.save");
        var result = templateService.saveTemplate(template);
        operationLogService.log("template.save", "template.save", template.getTemplateCode(), null);
        return ApiResponse.success(result);
    }

    @Operation(summary = "复制模板为草稿", description = "复制源模板内容+可换agent_config，新模板status=0；支持新建智能体自由组合")
    @PostMapping("/copy")
    public ApiResponse<ReportTemplate> copy(@RequestBody CopyRequest req) {
        permissionService.require("template.save");
        var result = templateService.copyTemplate(
                req.getSourceTemplateId(), req.getNewTemplateCode(), req.getNewTemplateName(), req.getNewAgentConfig());
        operationLogService.log("template.save", "template.copy", result.getTemplateCode(),
                "source=" + req.getSourceTemplateId());
        return ApiResponse.success(result);
    }

    /**
     * 仅更新模板的 Agent 编排配置（agent_config）—— 编辑器侧边栏「Agent编排」面板调用。
     * 不触碰 htmlContent/status/version，避免旧 iframe 编辑器保存时误清空编排。
     * POST /api/admin/template/{id}/agent-config
     */
    @Operation(summary = "更新Agent编排配置", description = "只更新agent_config列，不触碰htmlContent/status/version；保存前校验agentCode可识别")
    @PostMapping("/{id}/agent-config")
    public ApiResponse<ReportTemplate> updateAgentConfig(
            @Parameter(description = "模板ID") @PathVariable Long id,
            @RequestBody AgentConfigRequest request) {
        permissionService.require("template.save");
        var result = templateService.updateAgentConfig(id, request.getAgentConfig());
        operationLogService.log("template.save", "template.agent-config",
                String.valueOf(id), "agents=" + safeAgentCount(result));
        return ApiResponse.success(result);
    }

    /** 统计 agent_config 中编排的智能体数量（供操作日志，解析失败返回 0） */
    private int safeAgentCount(ReportTemplate t) {
        if (t == null || t.getAgentConfig() == null || t.getAgentConfig().isBlank()) return 0;
        com.fkw.reportengine.appscope.agent.AgentConfig cfg =
                com.fkw.reportengine.appscope.agent.AgentConfig.fromJson(t.getAgentConfig());
        return cfg != null ? cfg.getAgents().size() : 0;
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
     * 模板预览 —— 用测试数据渲染 HTML。
     *
     * <p>支持两种模式：
     * <ol>
     *   <li><b>无状态预览</b> — 直接传入 {@code htmlContent}，无需先保存模板，
     *       适用于编辑器实时预览</li>
     *   <li><b>已保存模板预览</b> — 传入 {@code templateId}，从数据库加载模板源码</li>
     * </ol>
     *
     * <p>渲染失败时不返回 500，而是在响应中附带错误信息和源码，方便调试。
     */
    @Operation(summary = "模板预览", description = "用测试数据渲染HTML预览，支持传入htmlContent做无状态预览")
    @PostMapping("/preview")
    public ApiResponse<String> preview(@RequestBody PreviewRequest request) {
        PreviewContext ctx = resolvePreviewContext(request);
        try {
            String rendered = templateRenderer.render(
                ctx.templateCode(), ctx.templateSource(), ctx.data());
            return ApiResponse.success(rendered);
        } catch (Exception e) {
            // 渲染失败不抛异常，返回错误信息 + 源码方便调试
            log.warn("预览渲染失败: {}", e.getMessage(), e);
            return ApiResponse.success("RENDER_ERROR: " + e.getMessage() + "\n\n" + ctx.templateSource());
        }
    }

    /**
     * 模板 PDF 预览（TASK-PDF-08）：与 /preview 同一渲染链路 → PdfRenderer（openhtmltopdf|chromium）→ PDF 字节。
     *
     * <p>引擎选择（配置驱动）：请求显式传 {@code pdfEngine} 优先；否则已保存模板取模板 {@code pdf_engine}；
     * 无状态（htmlContent）预览默认 openhtmltopdf。草稿/未保存模板也可直接预览（设计 §51-52）。
     */
    @Operation(summary = "模板 PDF 预览", description = "与 preview 同参；渲染 HTML 后出 PDF（openhtmltopdf/chromium）")
    @PostMapping("/preview-pdf")
    public ResponseEntity<byte[]> previewPdf(@RequestBody PreviewRequest request) {
        PreviewContext ctx = resolvePreviewContext(request);
        String engineName = request.getPdfEngine();
        if (engineName == null || engineName.isBlank()) {
            engineName = ctx.template() != null ? ctx.template().getPdfEngine() : null;
        }
        PdfRenderer renderer = pdfRendererRegistry.resolve(engineName);
        String html;
        try {
            html = templateRenderer.render(ctx.templateCode(), ctx.templateSource(), ctx.data());
        } catch (Exception e) {
            log.warn("[TemplateAdmin] PDF 预览渲染失败: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "模板渲染失败: " + e.getMessage());
        }
        try {
            PdfRenderOptions options = PdfRenderOptions.defaults();
            byte[] pdf = renderer.render(html, options);
            pdfQualityChecker.validate(pdf, options,
                new PdfQualityChecker.QualityContext("preview", ctx.templateCode(), ""));
            String filename = (ctx.templateCode() != null ? ctx.templateCode() : "template") + "-preview.pdf";
            return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(pdf);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("[TemplateAdmin] PDF 预览生成失败: {}", e.getMessage(), e);
            throw new ApiException(ErrorCode.PDF_GENERATE_FAILED.getCode(), "PDF 预览生成失败: " + e.getMessage());
        }
    }

    /**
     * 解析预览上下文（preview 与 preview-pdf 共用）：
     * 模板源码（htmlContent 无状态优先 / templateId 已保存）、预览数据、agent mock、引擎所需模板对象。
     */
    private PreviewContext resolvePreviewContext(PreviewRequest request) {
        String templateCode;
        String templateSource;
        String agentConfig = request.getAgentConfig();
        ReportTemplate template = null;
        if (request.getHtmlContent() != null && !request.getHtmlContent().isBlank()) {
            // 无状态预览：直接渲染传入的源码，无需先保存
            // 使用唯一模板名避免 FreeMarker 缓存污染（固定名 stateless_preview 会被 MruCacheStorage 缓存旧模板）
            templateCode = "stateless_preview_" + java.util.UUID.randomUUID();
            templateSource = request.getHtmlContent();
        } else {
            // 已保存模板预览：从数据库加载
            template = templateService.findById(request.getTemplateId());
            if (template == null) {
                throw new ApiException(404, "模板不存在: " + request.getTemplateId());
            }
            templateCode = template.getTemplateCode();
            templateSource = template.getHtmlContent();
            // 已保存预览：未显式传 agent_config 时，从模板自身读取（编排预览场景）
            if (agentConfig == null || agentConfig.isBlank()) {
                agentConfig = template.getAgentConfig();
            }
        }
        // 使用请求中的预览数据，或默认 mock 数据
        Map<String, Object> data = request.getPreviewData() != null
                ? request.getPreviewData()
                : buildDefaultPreviewData(templateCode);
        // 编排可见性：按 agent_config 的 outputKey 注入占位 mock（putIfAbsent，不覆盖已有 ai 数据）
        injectAgentConfigMock(data, agentConfig, request.getTemplateId(), templateCode);
        return new PreviewContext(templateCode, templateSource, data, template);
    }

    /** 预览渲染上下文（preview / preview-pdf 共用） */
    private record PreviewContext(String templateCode, String templateSource,
                                  Map<String, Object> data, ReportTemplate template) {}

    /**
     * 编排可见性（TASK-1）：按 agent_config 的 agents[].outputKey 向 ai map 注入占位 mock，
     * 使模板中 ${ai.{outputKey}} 引用在预览时能看到"该智能体内容落在这里"。
     *
     * <p>语义约束：
     * <ul>
     *   <li>注入用 putIfAbsent —— 不覆盖 buildDefaultPreviewData / previewData 已有的 ai 值；</li>
     *   <li>无 agent_config / 解析失败 / agents 为空 → 零变更（zhiyuan 老预览不回归）；</li>
     *   <li>非法 agent_config 不阻断预览，但必须 WARN 记录 templateId/templateCode（禁空 catch），
     *       便于线上编排数据损坏时定位"预览为什么没有 agent 内容"。</li>
     * </ul>
     */
    private void injectAgentConfigMock(Map<String, Object> data, String agentConfig,
                                       Long templateId, String templateCode) {
        if (data == null) return;
        if (agentConfig == null || agentConfig.isBlank()) return;

        com.fkw.reportengine.appscope.agent.AgentConfig cfg;
        try {
            cfg = com.fkw.reportengine.appscope.agent.AgentConfig.fromJson(agentConfig);
        } catch (Exception e) {
            log.warn("[TemplateAdmin] preview 跳过 agent mock 注入: agent_config 解析异常, templateId={}, templateCode={}, error={}",
                templateId, templateCode, e.getMessage());
            return;
        }
        if (cfg == null || cfg.getAgents().isEmpty()) {
            log.warn("[TemplateAdmin] preview 跳过 agent mock 注入: agent_config 为空或结构非法, templateId={}, templateCode={}",
                templateId, templateCode);
            return;
        }

        Map<String, Object> ai = data.get("ai") instanceof Map<?, ?>
                ? castAi(data.get("ai"))
                : new java.util.LinkedHashMap<>();
        for (com.fkw.reportengine.appscope.agent.AgentSpec spec : cfg.getAgents()) {
            try {
                if (spec.getOutputKey() == null || spec.getOutputKey().isBlank()) {
                    log.warn("[TemplateAdmin] preview agent mock 注入跳过: outputKey 为空, agentCode={}, templateId={}",
                        spec.getAgentCode(), templateId);
                    continue;
                }
                if (!ai.containsKey(spec.getOutputKey())) {
                    ai.put(spec.getOutputKey(), "【智能体：" + resolveAgentName(spec.getAgentCode()) + "】此处为该智能体生成内容（预览占位）");
                }
            } catch (Exception e) {
                log.warn("[TemplateAdmin] preview agent mock 注入单个失败(继续): agentCode={}, outputKey={}, error={}",
                    spec.getAgentCode(), spec.getOutputKey(), e.getMessage());
            }
        }
        if (!ai.isEmpty()) {
            data.put("ai", ai);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castAi(Object v) {
        return (Map<String, Object>) v;
    }

    /** 查询 agent 中文名（AgentPromptRepository 无该记录时回退 agentCode） */
    private String resolveAgentName(String agentCode) {
        try {
            return agentPromptRepository.findByAgentCode(agentCode)
                    .map(com.fkw.reportengine.entity.AgentPrompt::getAgentName)
                    .filter(n -> n != null && !n.isBlank())
                    .orElse(agentCode);
        } catch (Exception e) {
            return agentCode;
        }
    }

    /**
     * 构建默认预览数据 —— 让模板在无真实数据时也能渲染出基本结构。
     *
     * <p>对于 E1/E2 模板额外注入完整的 AI mock 数据，使 12 个卡片全部渲染。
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
        data.put("schoolName", "预览中学");
        data.put("subjectCombination", "物理+化学+生物");

        Map<String, Object> student = new java.util.LinkedHashMap<>();
        student.put("studentId", 1L);
        student.put("score", 600);
        student.put("rank", 25000);
        student.put("beatPercent", 85);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "预览中学");
        data.put("student", student);

        // E1 短别名：V19 模板头部 #assign prov/subj/tScore/rnk 自 province/subjectCombination/student 派生，
        // 但用户编辑的模板可能直接引用 ${prov} 等短名，预览 mock 补齐避免 InvalidReferenceException
        data.put("prov", data.get("province"));
        data.put("subj", data.get("subjectCombination"));
        data.put("tScore", student.get("score"));
        data.put("rnk", student.get("rank"));

        data.put("scores", java.util.List.of());

        // E1 专用: AI 输出 mock (meta OK 状态, 让 12 卡片全部渲染)
        // 识别条件: 所有 zhiyuan_ 志愿模版 或 editor 的无状态预览
        if (templateCode != null && (templateCode.startsWith("zhiyuan_")
            || templateCode.startsWith("stateless_preview"))) {
            data.put("ai", buildMockAiOutput());

            // strategy_guide (Card 4 批次信息)
            data.put("strategyGuide", java.util.Map.of(
                "principles", java.util.List.of("冲稳保梯度合理搭配"),
                "commonErrors", java.util.List.of("只填报冲刺档志愿"),
                "provincialNote", "广东考生实行\"院校专业组\"填报模式，最多可填报45个志愿，该批次建议服从专业调剂以降低退档风险"));

            // recommend_majors (Card 8 推荐专业详情 + 新区块5-9数据)
            data.put("recommendMajors", java.util.Map.of("majors", java.util.List.of(
                mockMajor("计算机类", "A6", "与感兴趣学科方向相关; 契合职业理想",
                    java.util.List.of("软件工程师", "WEB前端开发", "软件测试", "IT技术支持"),
                    "88%-94%", 96000.0, 144000.0, 240000.0, "+2.7%",
                    new double[][]{{2022, 91.5}, {2023, 92.8}, {2024, 94.0}}),
                mockMajor("电子信息类", "A7", "综合志愿表与个人测评信息推荐",
                    java.util.List.of("电力工程师", "技术员", "电气工程师", "电工"),
                    "86%-92%", 84000.0, 120000.0, 180000.0, "+1.9%",
                    new double[][]{{2022, 88.0}, {2023, 89.5}, {2024, 90.2}}),
                mockMajor("临床医学", "B1", "综合志愿表与个人测评信息推荐",
                    java.util.List.of("临床医师", "医学研究员", "公共卫生", "医药代表"),
                    "92%-98%", 120000.0, 216000.0, 300000.0, "+0.8%",
                    new double[][]{{2022, 95.0}, {2023, 95.6}, {2024, 96.1}})
            )));

            // 内联 SVG 图表模型（与线上逻辑一致，Java 端预计算坐标）
            @SuppressWarnings("unchecked")
            java.util.List<Map<String, Object>> previewMajors =
                (java.util.List<Map<String, Object>>) ((Map<String, Object>) data.get("recommendMajors")).get("majors");
            Map<String, Object> salaryChart = com.fkw.reportengine.render.SvgChartAssembler.salaryChart(previewMajors);
            if (salaryChart != null) ((Map<String, Object>) data.get("ai")).put("salaryChart", salaryChart);
            Map<String, Object> empChart = com.fkw.reportengine.render.SvgChartAssembler.employmentChart(previewMajors);
            if (empChart != null) ((Map<String, Object>) data.get("ai")).put("empChart", empChart);

            // major_admission_history (Card 9 志愿专业录取历史 + fallback)
            data.put("majorHistory", java.util.Map.of("majors", java.util.List.of(
                java.util.Map.of("collegeName", "中山大学", "majorName", "计算机科学与技术",
                    "majorCode", "080901", "cwbType", "CHONG",
                    "history", java.util.List.of(
                        java.util.Map.of("year", 2025, "planNum", 18, "minRank", 18000, "minScore", 645),
                        java.util.Map.of("year", 2024, "planNum", 15, "minRank", 19000, "minScore", 640),
                        java.util.Map.of("year", 2023, "planNum", 12, "minRank", 20000, "minScore", 635))),
                java.util.Map.of("collegeName", "华南理工大学", "majorName", "软件工程",
                    "majorCode", "080902", "cwbType", "WEN",
                    "history", java.util.List.of(
                        java.util.Map.of("year", 2025, "planNum", 22, "minRank", 22000, "minScore", 625),
                        java.util.Map.of("year", 2024, "planNum", 20, "minRank", 23000, "minScore", 620)))
            )));

            // recommendation (Card 11 冲/稳/保推荐)
            data.put("recommendation", java.util.Map.of(
                "rush", java.util.Map.of("universityName", "中山大学", "majorName", "计算机科学与技术",
                    "majorCode", "080901", "enrollmentCode", "10558",
                    "admissionRate", 0.25, "minRank", 1500,
                    "comment", "近三年最低录取位次约1500名，属于合理冲刺范围"),
                "steady", java.util.Map.of("universityName", "华南理工大学", "majorName", "软件工程",
                    "majorCode", "080902", "enrollmentCode", "10561",
                    "admissionRate", 0.78, "minRank", 2200,
                    "comment", "近三年最低录取位次约2200名，录取概率较高"),
                "safety", java.util.Map.of("universityName", "暨南大学", "majorName", "电子信息工程",
                    "majorCode", "080701", "enrollmentCode", "10559",
                    "admissionRate", 0.96, "minRank", 5000,
                    "comment", "近三年最低录取位次约5000名，录取非常稳妥")
            ));
        }

        return data;
    }

    /**
     * 构建单个推荐专业 mock（含新模版区块6-9所需的 empGrowth/empRateTrend/industries/jobs）
     */
    private Map<String, Object> mockMajor(String name, String code, String matchReason,
                                          java.util.List<String> careers, String employmentRate,
                                          double avgSalary, double avgThreeSalary, double avgFiveSalary,
                                          String empGrowth, double[][] empRateTrend) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("majorName", name);
        m.put("majorCode", code);
        m.put("matchReason", matchReason);
        m.put("careers", careers);
        m.put("employmentRate", employmentRate);
        m.put("avgSalary", avgSalary);
        m.put("avgThreeSalary", avgThreeSalary);
        m.put("avgFiveSalary", avgFiveSalary);
        m.put("empGrowth", empGrowth);
        java.util.List<Map<String, Object>> trend = new java.util.ArrayList<>();
        for (double[] yr : empRateTrend) {
            trend.add(java.util.Map.of("year", (int) yr[0], "rate", yr[1]));
        }
        m.put("empRateTrend", trend);
        m.put("industries", java.util.List.of(
            java.util.Map.of("name", "软件/信息技术服务", "pct", 48),
            java.util.Map.of("name", "互联网/电子商务", "pct", 22),
            java.util.Map.of("name", "金融科技", "pct", 15),
            java.util.Map.of("name", "智能制造", "pct", 9),
            java.util.Map.of("name", "其他", "pct", 6)));
        m.put("jobs", java.util.List.of(
            java.util.Map.of("name", "全栈开发工程师", "badge", "高需求/能力全面", "salary", "15k - 28k",
                "demand", "极高", "desc", "负责前后端整体架构设计与开发，技术覆盖面广，晋升路径清晰。",
                "tags", java.util.List.of("React/Vue", "Node.js")),
            java.util.Map.of("name", "后端开发工程师", "badge", "核心系统/稳定性强", "salary", "14k - 26k",
                "demand", "高", "desc", "负责服务端核心系统设计与性能优化，是技术团队的中坚力量。",
                "tags", java.util.List.of("Java", "微服务")),
            java.util.Map.of("name", "算法工程师", "badge", "高技术壁垒", "salary", "20k - 40k",
                "demand", "高", "desc", "聚焦AI模型训练与落地，学历要求较高但薪资天花板高。",
                "tags", java.util.List.of("Python", "深度学习")),
            java.util.Map.of("name", "测试开发工程师", "badge", "质量保障/稳定", "salary", "12k - 20k",
                "demand", "中", "desc", "负责自动化测试平台搭建，保障系统交付质量。",
                "tags", java.util.List.of("自动化", "CI/CD"))));
        return m;
    }

    /**
     * E1/E2 预览用 mock AI 输出 —— 模拟 12 个卡片的 AI 分析结果，全部标记为 OK 状态。
     *
     * <p>包含：综合评价、填报合理性检查（6 项）、批次信息、分数位次分析、
     * 专业就业分析、就业趋势、录取趋势、推荐志愿、结论建议。
     * {@code meta} 字段全部为 OK，确保预览时所有卡片正常渲染。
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

        // 区块5: 专业深度解读 (Agent2b) — 4 维度：硬性门槛/学科衔接/就业深造/风险核验
        // 契约兼容双写：V38 新 key + 旧 key（线上库模板可能因 V38 行尾差异未升级，旧 key 兜底）
        ai.put("majorInsights", java.util.List.of(
            java.util.Map.of("majorName", "计算机类",
                "thresholdText", "无色盲色弱及视力硬性限制，不限文理选科，数学单科成绩需达良好水平。",
                "subjectBridgeText", "考生选科含物理/数学，与计算机类专业的高等数学、数据结构等核心课程衔接顺畅，建议高中阶段加强算法思维训练。",
                "careerPathText", "本科毕业即可就业，核心技术方向为软件开发/算法工程，深造可选择计算机科学硕士方向。",
                "riskCheckText", "考生兴趣学科含数学且霍兰德偏向研究型，与专业高度匹配，建议保持编程实践巩固方向。",
                "visionText", "无色盲色弱及视力硬性限制，不限文理选科，数学单科成绩需达良好水平。",
                "bodyText", "考生选科含物理/数学，与计算机类专业的高等数学、数据结构等核心课程衔接顺畅，建议高中阶段加强算法思维训练。",
                "intentText", "本科毕业即可就业，核心技术方向为软件开发/算法工程，深造可选择计算机科学硕士方向。",
                "evalText", "考生兴趣学科含数学且霍兰德偏向研究型，与专业高度匹配，建议保持编程实践巩固方向。"),
            java.util.Map.of("majorName", "电子信息类",
                "thresholdText", "部分硬件实验对辨色力有要求，考生无色盲色弱符合报考；数学/物理单科需达优良。",
                "subjectBridgeText", "选科含物理，与电子信息类的电路分析、信号处理等核心课程衔接良好，建议提前接触电子设计基础。",
                "careerPathText", "本科可就业于硬件/嵌入式方向，研发岗通常需深造，建议根据职业目标规划读研。",
                "riskCheckText", "MBTI偏逻辑分析与工程研发匹配度高，无冲突，建议关注实践动手能力培养。",
                "visionText", "部分硬件实验对辨色力有要求，考生无色盲色弱符合报考；数学/物理单科需达优良。",
                "bodyText", "选科含物理，与电子信息类的电路分析、信号处理等核心课程衔接良好，建议提前接触电子设计基础。",
                "intentText", "本科可就业于硬件/嵌入式方向，研发岗通常需深造，建议根据职业目标规划读研。",
                "evalText", "MBTI偏逻辑分析与工程研发匹配度高，无冲突，建议关注实践动手能力培养。"),
            java.util.Map.of("majorName", "临床医学",
                "thresholdText", "医学类要求无色盲色弱，矫正视力正常即可报考；不限选科但需满足生物/化学单科要求。",
                "subjectBridgeText", "选科含化学/生物，与临床医学的系统解剖、生理学等核心课程衔接紧密，建议强化生物化学基础。",
                "careerPathText", "临床医学基本需读研（规培），本科毕业无法直接执业，核心方向为临床医生/医学研究。",
                "riskCheckText", "考生接受长学制且职业理想契合医学，无冲突；但学习周期长，建议结合家庭规划评估。",
                "visionText", "医学类要求无色盲色弱，矫正视力正常即可报考；不限选科但需满足生物/化学单科要求。",
                "bodyText", "选科含化学/生物，与临床医学的系统解剖、生理学等核心课程衔接紧密，建议强化生物化学基础。",
                "intentText", "临床医学基本需读研（规培），本科毕业无法直接执业，核心方向为临床医生/医学研究。",
                "evalText", "考生接受长学制且职业理想契合医学，无冲突；但学习周期长，建议结合家庭规划评估。")));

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
            "suggestions", "保持现有冲稳保梯度结构;适当增加1-2所省外院校分散地域风险;重点关注招生计划变动",
            "grade", "A+ 级（结构优秀）",
            "conclusions", java.util.List.of(
                java.util.Map.of("title", "梯度结构合理", "text", "冲稳保比例恰当，保底志愿覆盖充分，滑档风险较低。"),
                java.util.Map.of("title", "专业方向聚焦", "text", "志愿集中于计算机/电子信息方向，与兴趣测评结果一致。"),
                java.util.Map.of("title", "地域略显集中", "text", "院校主要集中在珠三角地区，建议适度分散以对冲地域风险。")),
            "tips", java.util.List.of(
                java.util.Map.of("title", "勾选服从调剂", "text", "所有志愿建议勾选服从专业调剂，降低退档风险。"),
                java.util.Map.of("title", "核对选科要求", "text", "提交前逐项核对目标专业组的选考科目要求。"),
                java.util.Map.of("title", "关注计划变动", "text", "填报截止前关注目标院校招生计划增减动态。"))));

        // Meta 状态 (全部 OK, 让 12 卡片全部渲染)
        Map<String, String> meta = new java.util.LinkedHashMap<>();
        meta.put("rationality", "OK");
        meta.put("employment", "OK");
        meta.put("majorInsight", "OK");
        meta.put("recommend", "OK");
        meta.put("overall", "OK");
        ai.put("meta", meta);

        ai.put("fallback", new java.util.LinkedHashMap<>());

        return ai;
    }

    /**
     * 模板版本历史（旧格式，从 published_versions JSON 字段反序列化）。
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
     * 模板改动日志 —— 查询模板的字段级变更审计记录。
     * GET /api/admin/template/{id}/change-logs
     */
    @Operation(summary = "模板改动日志", description = "查询模板的字段级变更审计记录(时间倒序)")
    @GetMapping("/{id}/change-logs")
    public ApiResponse<List<TemplateChangeLog>> changeLogs(@Parameter(description = "模板ID") @PathVariable Long id) {
        return ApiResponse.success(templateChangeLogRepository.findByTemplateIdOrderByChangedAtDesc(id));
    }

    /**
     * 数据源连接测试。
     *
     * <p>通过 {@link DataSourceAdapterRegistry} 解析适配器并发起测试查询，
     * 成功时返回数据字段名列表，失败时返回错误信息。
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
     * 发布模板（支持双维度灰度）。
     *
     * <p>灰度策略：
     * <ul>
     *   <li>{@code versionGrayPercent} — 版本灰度，控制新版本流量的百分比</li>
     *   <li>{@code agentGrayPercent} — Agent 灰度，控制 AI Agent 新策略流量的百分比</li>
     * </ul>
     * 白名单用户不受灰度比例限制，始终命中最新版本。
     */
    @Operation(summary = "发布模板", description = "支持version_gray+agent_gray双维度灰度")
    @PostMapping("/publish")
    public ApiResponse<Void> publish(@Valid @RequestBody PublishRequest request) {
        permissionService.require("template.publish");
        templateService.publishTemplate(
            request.getTemplateId(),
            request.getVersionGrayPercent(),
            request.getAgentGrayPercent()
        );
        operationLogService.log("template.publish", "template.publish", String.valueOf(request.getTemplateId()),
                "versionGray=" + request.getVersionGrayPercent() + ", agentGray=" + request.getAgentGrayPercent());
        return ApiResponse.success();
    }

    /**
     * 一键回滚 —— 灰度比例归零，状态回到已发布。
     */
    @Operation(summary = "一键回滚", description = "灰度比例归零，状态回到已发布")
    @PostMapping("/rollback")
    public ApiResponse<Void> rollback(@RequestBody RollbackRequest request) {
        permissionService.require("template.rollback");
        templateService.rollbackTemplate(request.getTemplateId());
        operationLogService.log("template.rollback", "template.rollback", String.valueOf(request.getTemplateId()), null);
        return ApiResponse.success();
    }

    /**
     * 下线模板 —— 状态改为已下线(3)并清除缓存。
     */
    @Operation(summary = "下线模板", description = "模板状态改为已下线(3)，并清除缓存")
    @PostMapping("/{id}/offline")
    public ApiResponse<Void> offline(@Parameter(description = "模板ID") @PathVariable Long id) {
        permissionService.require("template.rollback");
        templateService.offlineTemplate(id);
        operationLogService.log("template.rollback", "template.offline", String.valueOf(id), null);
        return ApiResponse.success();
    }

    /**
     * 取消发布 —— 已发布/灰度/下线模板回到草稿(0)，可继续编辑或删除。
     */
    @Operation(summary = "取消发布", description = "已发布/灰度/下线模板回到草稿(0)，灰度比例归零")
    @PostMapping("/{id}/unpublish")
    public ApiResponse<Void> unpublish(@Parameter(description = "模板ID") @PathVariable Long id) {
        permissionService.require("template.save");
        templateService.unpublishTemplate(id);
        operationLogService.log("template.save", "template.unpublish", String.valueOf(id), null);
        return ApiResponse.success();
    }

    @Operation(summary = "删除模板", description = "物理删除模板及关联章节")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@Parameter(description = "模板ID") @PathVariable Long id) {
        permissionService.require("template.save");
        templateService.deleteTemplate(id);
        operationLogService.log("template.save", "template.delete", String.valueOf(id), null);
        return ApiResponse.success();
    }

    /**
     * 变量契约分析 —— 获取模板的完整变量分析报告。
     *
     * <p>基于 AST 提取模板中所有变量引用，进行类型推断，
     * 并与数据源字段做交叉校验，生成分析报告供编辑器展示。
     */
    @Operation(summary = "变量契约分析", description = "AST提取+类型推断+数据源交叉校验报告")
    @GetMapping("/{id}/variables")
    public ApiResponse<VariableContractService.TemplateVariableReport> analyzeVariables(@Parameter(description = "模板ID") @PathVariable Long id) {
        ReportTemplate template = templateService.findById(id);
        VariableContractService.TemplateVariableReport report = variableContractService.analyzeTemplate(template);
        return ApiResponse.success(report);
    }

    /**
     * 变量契约校验（不保存） —— 仅执行 AST 提取和校验，用于编辑器实时检查。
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
     * 章节变量分析 —— 分析每个章节的变量依赖关系。
     */
    @Operation(summary = "章节变量分析", description = "分析每个章节的变量依赖")
    @GetMapping("/{id}/section-variables")
    public ApiResponse<List<VariableContractService.SectionVariableReport>> analyzeSectionVariables(@Parameter(description = "模板ID") @PathVariable Long id) {
        List<VariableContractService.SectionVariableReport> reports = variableContractService.analyzeSections(id);
        return ApiResponse.success(reports);
    }

    /**
     * 变量目录 —— 返回中文变量目录供编辑器动态拉取。
     *
     * <p>失败时前端自动降级到静态数据，不阻塞编辑器使用。
     */
    @Operation(summary = "变量目录", description = "返回中文变量目录供编辑器动态拉取，失败时前端降级到静态数据")
    @GetMapping("/{id}/variable-catalog")
    public ApiResponse<VariableContractService.VariableCatalogResponse> variableCatalog(
            @Parameter(description = "模板ID") @PathVariable Long id) {
        VariableContractService.VariableCatalogResponse catalog = variableContractService.resolveCatalog(id);
        return ApiResponse.success(catalog);
    }

    // ============================================================
    //  编辑器辅助
    // ============================================================

    /**
     * Section 类型列表 —— 返回可用 Section Type 供编辑器下拉选择。
     */
    @Operation(summary = "Section类型列表", description = "返回可用Section Type供编辑器选择")
    @GetMapping("/section-types")
    public ApiResponse<List<SectionType>> getSectionTypes() {
        return ApiResponse.success(sectionTypeRepository.findAll());
    }

    // ============================================================
    //  白名单管理
    // ============================================================

    /**
     * 添加用户到白名单 —— VERSION/AGENT 双维度。
     */
    @Operation(summary = "添加白名单", description = "单个用户添加到灰度白名单(VERSION/AGENT双维度)")
    @PostMapping("/whitelist/add")
    public ApiResponse<Void> addToWhiteList(@Valid @RequestBody WhiteListRequest request) {
        grayWhiteListService.addToWhiteList(request.getTemplateCode(), request.getUserId(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 从白名单移除用户。
     */
    @Operation(summary = "移除白名单", description = "单个用户从灰度白名单移除")
    @PostMapping("/whitelist/remove")
    public ApiResponse<Void> removeFromWhiteList(@Valid @RequestBody WhiteListRequest request) {
        grayWhiteListService.removeFromWhiteList(request.getTemplateCode(), request.getUserId(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 批量添加白名单。
     */
    @Operation(summary = "批量添加白名单", description = "批量添加用户到灰度白名单")
    @PostMapping("/whitelist/batch")
    public ApiResponse<Void> batchAddToWhiteList(@Valid @RequestBody BatchWhiteListRequest request) {
        grayWhiteListService.addBatch(request.getTemplateCode(), request.getUserIds(), request.getDimension());
        return ApiResponse.success();
    }

    /**
     * 查询白名单列表 —— 返回用户 ID 集合及总人数。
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

    // ============================================================
    //  运营看板
    // ============================================================

    /**
     * 转化漏斗 —— generate → success → purchase 各阶段计数。
     */
    @Operation(summary = "转化漏斗", description = "generate→success→purchase转化漏斗")
    @GetMapping("/funnel")
    public ApiResponse<ReportBizTracker.FunnelData> funnel(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        return ApiResponse.success(reportBizTracker.getFunnel(startDate, endDate));
    }

    /**
     * 每日统计 —— 日生成量 / 成功率 / 付费量。
     */
    @Operation(summary = "每日统计", description = "日生成量/成功率/付费量")
    @GetMapping("/daily-stats")
    public ApiResponse<List<ReportBizTracker.DailyStats>> dailyStats(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate) {
        return ApiResponse.success(reportBizTracker.getDailyStats(startDate, endDate));
    }

    /**
     * 热门模板 TOP N —— 按生成量降序排列。
     */
    @Operation(summary = "热门模板TOP10", description = "按生成量排名")
    @GetMapping("/top-templates")
    public ApiResponse<List<ReportBizTracker.TemplateRank>> topTemplates(
            @RequestParam LocalDate startDate,
            @RequestParam LocalDate endDate,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return ApiResponse.success(reportBizTracker.getTopTemplates(startDate, endDate, limit));
    }

    // ============================================================
    //  请求/响应 DTO
    // ============================================================

    /**
     * 模板预览请求。
     */
    @Data
    public static class PreviewRequest {
        /** 模板 ID（与 htmlContent 二选一） */
        private Long templateId;
        /** 预览时注入的测试数据 */
        private Map<String, Object> previewData;
        /** 可选：直接传入模板源码做无状态渲染（无需先保存），优先于 templateId */
        private String htmlContent;
        /** 可选：agent_config JSON（编排预览时传入，向 ai map 注入占位 mock；无则零变更） */
        private String agentConfig;
        /** 可选：PDF 预览指定引擎（openhtmltopdf|chromium；空=已保存模板取 pdf_engine，无状态默认 openhtmltopdf） */
        private String pdfEngine;
    }

    /**
     * 复制模板请求。
     */
    @Data
    public static class CopyRequest {
        /** 源模板 ID */
        private Long sourceTemplateId;
        /** 新模板 code */
        private String newTemplateCode;
        /** 新模板名称 */
        private String newTemplateName;
        /** 新 agent_config JSON（可换编排，含新建智能体） */
        private String newAgentConfig;
    }

    /**
     * 更新 agent_config 请求。
     */
    @Data
    public static class AgentConfigRequest {
        /** agent_config JSON（可含新建智能体；空串/空白 = 清空编排） */
        private String agentConfig;
    }

    /**
     * 模板发布请求。
     */
    @Data
    public static class PublishRequest {
        /** 模板 ID */
        private Long templateId;
        /** 版本灰度百分比 (0-100)，默认 100 即全量发布 */
        @Min(0) @Max(100)
        private Integer versionGrayPercent = 100;
        /** Agent 灰度百分比 (0-100)，默认 0 */
        @Min(0) @Max(100)
        private Integer agentGrayPercent = 0;
    }

    /**
     * 模板回滚请求。
     */
    @Data
    public static class RollbackRequest {
        /** 模板 ID */
        private Long templateId;
    }

    /**
     * 变量校验请求（不保存模板，仅校验）。
     */
    @Data
    public static class ValidateVariablesRequest {
        /** 模板编码 */
        private String templateCode;
        /** 模板名称 */
        private String name;
        /** 模板 HTML 源码 */
        private String templateHtml;
        /** 数据源配置 JSON */
        private String dataSourceConfig;
    }

    /**
     * 数据源连接测试请求。
     */
    @Data
    public static class DataSourceTestRequest {
        /** 数据源类型，如 mysql、http、redis */
        private String type;
        /** 数据源连接配置 */
        private Map<String, Object> config;
        /** 测试查询参数 */
        private Map<String, Object> params;
    }

    /**
     * 数据源连接测试结果。
     */
    @Data
    public static class DataSourceTestResult {
        /** 是否连接成功 */
        private boolean success;
        /** 成功时返回的数据字段名列表 */
        private List<String> resultKeys;
        /** 失败时的错误信息 */
        private String error;
    }

    /**
     * 白名单单用户操作请求。
     */
    @Data
    public static class WhiteListRequest {
        /** 模板编码 */
        @NotBlank
        private String templateCode;
        /** 用户 ID */
        @NotNull
        private Long userId;
        /** 灰度维度：VERSION 或 AGENT */
        @NotBlank
        private String dimension;
    }

    /**
     * 白名单批量添加请求。
     */
    @Data
    public static class BatchWhiteListRequest {
        /** 模板编码 */
        @NotBlank
        private String templateCode;
        /** 用户 ID 集合 */
        @NotNull
        private Set<Long> userIds;
        /** 灰度维度：VERSION 或 AGENT */
        @NotBlank
        private String dimension;
    }

    /**
     * 白名单查询响应。
     */
    @Data
    public static class WhiteListResponse {
        /** 白名单用户 ID 集合 */
        private Set<Long> userIds;
        /** 白名单总数 */
        private Long total;

        public WhiteListResponse(Set<Long> userIds, Long total) {
            this.userIds = userIds;
            this.total = total;
        }
    }
}
