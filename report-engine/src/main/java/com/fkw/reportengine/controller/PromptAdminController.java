package com.fkw.reportengine.controller;

import com.fkw.common.ApiResponse;
import com.fkw.reportengine.appscope.agent.PromptResolver;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.entity.AgentPromptChangeLog;
import com.fkw.reportengine.entity.AgentPromptVersion;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.service.AgentPromptReferenceService;
import com.fkw.reportengine.service.AgentPromptService;
import com.fkw.reportengine.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提示词管理后台接口 — /api/admin/prompt/**（复用 AdminAuthFilter 鉴权）。
 *
 * <p>功能：列表/当前/版本历史/改动日志/save/publish/rollback/diff/references/
 * contract/mock-context/render-preview/prompt-global。
 *
 * <p>状态机语义透传 AgentPromptService（设计 v1.3 §四）：
 * <ul>
 *   <li>save 仅静态校验（标红可存，warnings 返回）；</li>
 *   <li>publish 双校验 409（PromptConflictException → HTTP 409）+ 白名单/mock render 门禁；</li>
 *   <li>无草稿 publish → HTTP 400；version 数值递增；</li>
 *   <li>rollback 以历史内容发新版本。</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/prompt")
@Tag(name = "提示词管理", description = "提示词版本管理/试渲染/契约/对象引用")
public class PromptAdminController {

    private final AgentPromptService promptService;
    private final AgentPromptReferenceService referenceService;
    private final PromptResolver promptResolver;
    private final TemplateRenderer templateRenderer;
    private final TemplateService templateService;
    private final StringRedisTemplate redisTemplate;
    private final com.fkw.reportengine.service.PromptSmokeService smokeService;
    private final com.fkw.reportengine.service.AdminPermissionService permissionService;
    private final com.fkw.reportengine.audit.AdminOperationLogService operationLogService;
    private final com.fkw.reportengine.render.MockAiFactory mockAiFactory;
    private final com.fkw.reportengine.service.PromptCompareService compareService;

    public PromptAdminController(AgentPromptService promptService,
                                 AgentPromptReferenceService referenceService,
                                 PromptResolver promptResolver,
                                 TemplateRenderer templateRenderer,
                                 TemplateService templateService,
                                 StringRedisTemplate redisTemplate,
                                 com.fkw.reportengine.service.PromptSmokeService smokeService,
                                 com.fkw.reportengine.service.AdminPermissionService permissionService,
                                 com.fkw.reportengine.audit.AdminOperationLogService operationLogService,
                                 com.fkw.reportengine.render.MockAiFactory mockAiFactory,
                                 com.fkw.reportengine.service.PromptCompareService compareService) {
        this.promptService = promptService;
        this.referenceService = referenceService;
        this.promptResolver = promptResolver;
        this.templateRenderer = templateRenderer;
        this.templateService = templateService;
        this.redisTemplate = redisTemplate;
        this.smokeService = smokeService;
        this.permissionService = permissionService;
        this.operationLogService = operationLogService;
        this.mockAiFactory = mockAiFactory;
        this.compareService = compareService;
    }

    // ============================================================
    //  查询
    // ============================================================

    @Operation(summary = "提示词列表", description = "按模块过滤，返回 agent + 引用模板概览")
    @GetMapping("/list")
    public ApiResponse<List<Map<String, Object>>> list(@RequestParam(required = false) String module) {
        return ApiResponse.success(referenceService.listWithReferences(module));
    }

    @Operation(summary = "当前发布版 + 草稿")
    @GetMapping("/{agentCode}/current")
    public ApiResponse<Map<String, Object>> current(@PathVariable String agentCode) {
        return ApiResponse.success(promptService.current(agentCode));
    }

    @Operation(summary = "版本历史", description = "按版本表自增 id 倒序（最新在前），含冒烟状态")
    @GetMapping("/{agentCode}/versions")
    public ApiResponse<List<AgentPromptVersion>> versions(@PathVariable String agentCode) {
        return ApiResponse.success(promptService.versions(agentCode));
    }

    @Operation(summary = "改动日志", description = "SAVE/PUBLISH/ROLLBACK 时间倒序")
    @GetMapping("/{agentCode}/change-logs")
    public ApiResponse<List<AgentPromptChangeLog>> changeLogs(@PathVariable String agentCode) {
        return ApiResponse.success(promptService.changeLogs(agentCode));
    }

    @Operation(summary = "版本 diff", description = "返回两版本内容供前端 side-by-side 渲染")
    @GetMapping("/diff")
    public ApiResponse<Map<String, Object>> diff(
            @RequestParam String agentCode,
            @RequestParam String fromVersion,
            @RequestParam String toVersion) {
        return ApiResponse.success(promptService.diff(agentCode, fromVersion, toVersion));
    }

    @Operation(summary = "对象引用", description = "引用该 agent 的模板清单 + reportId + online 标记（服务端计算）")
    @GetMapping("/{agentCode}/references")
    public ApiResponse<List<Map<String, Object>>> references(@PathVariable String agentCode) {
        return ApiResponse.success(referenceService.references(agentCode));
    }

    @Operation(summary = "冒烟结果", description = "指定版本的冒烟状态（PASS/WARN/FAIL/RUNNING/NOT_RUN）")
    @GetMapping("/{agentCode}/smoke-result")
    public ApiResponse<Map<String, Object>> smokeResult(@PathVariable String agentCode,
                                                        @RequestParam String version) {
        return ApiResponse.success(promptService.smokeResult(agentCode, version));
    }

    @Operation(summary = "重新验证", description = "手动触发冒烟（新 run），返回新 run_id")
    @PostMapping("/{agentCode}/resmoke")
    public ApiResponse<Map<String, Object>> resmoke(@PathVariable String agentCode,
                                                    @RequestParam String version) {
        permissionService.require("prompt.resmoke");
        String runId = smokeService.resmoke(agentCode, version);
        operationLogService.log("prompt.resmoke", "prompt.resmoke", agentCode, "version=" + version);
        return ApiResponse.success(Map.of("runId", runId));
    }

    @Operation(summary = "提示词对比生成", description = "旧发布版 vs 草稿分别调大模型，返回两栏结果（同一 mock 上下文+全局约束）")
    @PostMapping("/compare")
    public ApiResponse<Map<String, Object>> compare(@RequestBody CompareRequest req) {
        permissionService.require("prompt.compare");
        Map<String, Object> result = compareService.compare(req.getAgentCode(), req.getContent(), req.getTemplateCode());
        operationLogService.log("prompt.compare", "prompt.compare", req.getAgentCode(),
                "template=" + (req.getTemplateCode() != null ? req.getTemplateCode() : "auto")
                        + ", error=" + result.getOrDefault("error", "none"));
        return ApiResponse.success(result);
    }

    // ============================================================
    //  save / publish / rollback
    // ============================================================

    @Operation(summary = "保存草稿", description = "仅静态校验（标红可存）；revision 陈旧 → HTTP 409")
    @PostMapping("/save")
    public ApiResponse<AgentPromptService.SaveResult> save(@RequestBody SaveRequest req) {
        permissionService.require("prompt.save");
        var result = promptService.save(req.getAgentCode(), req.getContent(), req.getRevision());
        operationLogService.log("prompt.save", "prompt.save", req.getAgentCode(), "revision=" + result.revision());
        return ApiResponse.success(result);
    }

    @Operation(summary = "新建智能体", description = "中文名自动生成 agentCode（拼音+序号），入库 v1.0/PUBLISHED，立即可被模板识别")
    @PostMapping("/create")
    public ApiResponse<AgentPromptService.CreateResult> create(@RequestBody CreateRequest req) {
        permissionService.require("prompt.save");
        var result = promptService.create(req.getModule(), req.getAgentName(), req.getContent());
        operationLogService.log("prompt.save", "prompt.create", result.agentCode(),
                "module=" + req.getModule() + ", name=" + req.getAgentName());
        return ApiResponse.success(result);
    }

    @Operation(summary = "删除智能体", description = "物理删除主表/版本/草稿/日志；若被模板引用需先确认")
    @DeleteMapping("/{agentCode}")
    public ApiResponse<Void> delete(@PathVariable String agentCode) {
        permissionService.require("prompt.save");
        promptService.delete(agentCode);
        operationLogService.log("prompt.save", "prompt.delete", agentCode, null);
        return ApiResponse.success();
    }

    @Operation(summary = "发布草稿", description = "双校验 409 + 白名单/mock render 门禁，失败草稿不变；无草稿 400")
    @PostMapping("/{agentCode}/publish")
    public ApiResponse<AgentPromptService.PublishResult> publish(@PathVariable String agentCode,
                                                                 @RequestBody PublishRequest req) {
        permissionService.require("prompt.publish");
        var result = promptService.publish(agentCode, req.getBaseVersion(), req.getRevision());
        operationLogService.log("prompt.publish", "prompt.publish", agentCode, "version=" + result.version());
        return ApiResponse.success(result);
    }

    @Operation(summary = "回滚到历史版本", description = "以历史内容发布为新版本；审计 from/to/created/reason")
    @PostMapping("/{agentCode}/rollback")
    public ApiResponse<AgentPromptService.PublishResult> rollback(@PathVariable String agentCode,
                                                                  @RequestBody RollbackRequest req) {
        permissionService.require("prompt.rollback");
        String reason = req.getReason() != null ? req.getReason() : AgentPromptChangeLog.REASON_MANUAL;
        var result = promptService.rollback(agentCode, req.getTargetVersion(), reason);
        operationLogService.log("prompt.rollback", "prompt.rollback", agentCode, "target=" + req.getTargetVersion());
        return ApiResponse.success(result);
    }

    @Operation(summary = "一键回滚到最近已验证版本", description = "目标=最近 smoke_status∈{PASS,WARN} 的发布版（按自增 id 倒序）；无则 404 + 置灰提示")
    @PostMapping("/{agentCode}/rollback-to-verified")
    public ApiResponse<AgentPromptService.PublishResult> rollbackToVerified(@PathVariable String agentCode) {
        permissionService.require("prompt.rollback");
        var result = promptService.rollbackToLastVerified(agentCode);
        operationLogService.log("prompt.rollback", "prompt.rollback-to-verified", agentCode, "version=" + result.version());
        return ApiResponse.success(result);
    }

    // ============================================================
    //  契约 / mock 上下文 / 试渲染
    // ============================================================

    @Operation(summary = "契约上下文键", description = "白名单键 + 各键契约字段（前端补全/校验数据源，不硬编码）")
    @GetMapping("/contract/context-keys")
    public ApiResponse<List<Map<String, Object>>> contextKeys() {
        return ApiResponse.success(buildContextKeys());
    }

    @Operation(summary = "按模板契约生成样例 mock 上下文", description = "playground 与冒烟共用")
    @GetMapping("/contract/mock-context")
    public ApiResponse<Map<String, Object>> mockContext(@RequestParam String templateCode) {
        return ApiResponse.success(buildMockContext(templateCode));
    }

    @Operation(summary = "试渲染", description = "不落库、不写执行日志（与生成主链路隔离）")
    @PostMapping("/render-preview")
    public ApiResponse<String> renderPreview(@RequestBody RenderPreviewRequest req) {
        ReportTemplate template = templateService.findByCode(req.getTemplateCode());
        if (template == null) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                    "模板不存在: " + req.getTemplateCode());
        }
        Map<String, Object> data = req.getPreviewData() != null && !req.getPreviewData().isEmpty()
                ? req.getPreviewData() : buildMockContext(req.getTemplateCode());
        // 注入 mock ai.*（复用 MockAiFactory：zhiyuan 旧链路注入 ZyDiagnosis 完整键，新链路注入 outputKey + meta）
        if (!data.containsKey("ai")) {
            data.put("ai", mockAiFactory.build(template.getTemplateCode(), template.getAgentConfig()));
        }
        try {
            String rendered = templateRenderer.render(template.getTemplateCode(), template.getHtmlContent(), data);
            return ApiResponse.success(rendered);
        } catch (Exception e) {
            log.warn("试渲染失败: templateCode={}, error={}", req.getTemplateCode(), e.getMessage());
            return ApiResponse.success("RENDER_ERROR: " + e.getMessage());
        }
    }

    // ============================================================
    //  全局约束（拍板 #2：前端可调，Redis 单份）
    // ============================================================

    @Operation(summary = "读取全局输出约束", description = "Redis 优先，缺失返回 Code 常量兜底")
    @GetMapping("/config/prompt-global")
    public ApiResponse<Map<String, Object>> getGlobalConstraints() {
        String current = null;
        if (redisTemplate != null) {
            try {
                current = redisTemplate.opsForValue().get(PromptResolver.GLOBAL_CONSTRAINTS_REDIS_KEY);
            } catch (Exception ignored) { }
        }
        String resolved = current != null && !current.isBlank()
                ? current : com.fkw.reportengine.appscope.agent.SxpgPromptCatalog.GLOBAL_OUTPUT_CONSTRAINTS;
        return ApiResponse.success(Map.of(
                "content", resolved,
                "source", current != null && !current.isBlank() ? "redis" : "code-fallback"));
    }

    @Operation(summary = "更新全局输出约束", description = "写 Redis 即时生效，失效 resolver 缓存（super_admin）")
    @PostMapping("/config/prompt-global")
    public ApiResponse<Map<String, Object>> updateGlobalConstraints(@RequestBody GlobalConstraintsRequest req) {
        permissionService.require("prompt.global");
        if (req.getContent() == null || req.getContent().isBlank()) {
            return ApiResponse.fail(com.fkw.common.ErrorCode.PARAM_INVALID.getCode(), "约束内容不能为空");
        }
        if (redisTemplate != null) {
            redisTemplate.opsForValue().set(PromptResolver.GLOBAL_CONSTRAINTS_REDIS_KEY, req.getContent());
        }
        promptResolver.evictAll();
        operationLogService.log("prompt.global", "prompt.global.update", "GLOBAL_CONSTRAINTS", null);
        log.info("[PromptGlobal] 全局约束已更新，操作人={}", currentUsername());
        return ApiResponse.success(Map.of("content", req.getContent(), "source", "redis"));
    }

    // ============================================================
    //  409 冲突处理
    // ============================================================

    @ExceptionHandler(PromptConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(PromptConflictException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 409);
        body.put("message", e.getMessage());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("currentRevision", e.getCurrentRevision());
        detail.put("currentVersion", e.getCurrentVersion());
        detail.put("draftUpdatedBy", e.getDraftUpdatedBy());
        detail.put("draftUpdatedAt", e.getDraftUpdatedAt());
        body.put("data", detail);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    // ============================================================
    //  内部
    // ============================================================

    private List<Map<String, Object>> buildContextKeys() {
        // 白名单键（与 GenericPromptAgent.WHITELIST_KEYS 一致，单一契约源）
        String[][] keys = {
            {"student", "学生档案（姓名/省份/年级/选科/成绩/排名等）"},
            {"sxpg", "升学评估定位（层级/位次/推荐院校）"},
            {"scores", "成绩快照列表（各次考试总分/排名/各科分数）"},
            {"xkpt", "选科沙盘（推荐组合/专业覆盖率/优势方向）"},
            {"interest", "兴趣测评（霍兰德/MBTI/兴趣学科/职业理想）"},
            {"dysx", "多元升学（推荐路径/匹配度/申请要点）"},
            {"profile", "学生画像（学科兴趣/竞赛/家庭条件/路径意向）"},
            {"xqzd", "学情诊断（优势学科/短板/提分方案）"},
        };
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (String[] k : keys) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", k[0]);
            m.put("desc", k[1]);
            out.add(m);
        }
        return out;
    }

    private Map<String, Object> buildMockContext(String templateCode) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reportTitle", "样例报告");
        data.put("studentId", 1L);
        data.put("userId", 1L);
        data.put("level", 1);
        data.put("province", "广东");
        data.put("batch", "本科批");
        data.put("subjectType", "物理类");
        data.put("schoolName", "样例中学");
        data.put("subjectCombination", "物理+化学+生物");
        // 旧链路志愿模板（zhiyuan_*，走 ZyDiagnosisOrchestrator）用 student.rank/score/provinceRankPercent 等字段
        if (templateCode != null && templateCode.startsWith("zhiyuan_")) {
            data.put("student", Map.ofEntries(
                    Map.entry("name", "张同学"), Map.entry("enrollArea", "广东"), Map.entry("grade", "高二"),
                    Map.entry("highSchoolName", "样例中学"), Map.entry("primarySubject", "物理"),
                    Map.entry("secondarySubject", "化学,生物"), Map.entry("score", 620), Map.entry("rank", 25000),
                    Map.entry("provinceRankPercent", 85.0), Map.entry("subjectCombination", "物理+化学+生物"),
                    Map.entry("totalScore", 620), Map.entry("classRank", 5),
                    Map.entry("gradeRank", 50), Map.entry("gradeNumber", 800)));
            data.put("scores", List.of(Map.of(
                    "examName", "期中", "examDate", "2026-05-01", "totalScore", 610,
                    "scores", List.of(Map.of("subjectName", "数学", "score", 120)))));
        } else {
            data.put("student", Map.of(
                    "name", "张同学", "enrollArea", "广东", "grade", "高二",
                    "highSchoolName", "样例中学", "primarySubject", "物理",
                    "secondarySubject", "化学,生物", "totalScore", 620,
                    "classRank", 5, "gradeRank", 50, "gradeNumber", 800));
            data.put("scores", List.of(Map.of(
                    "examName", "期中", "examDate", "2026-05-01", "totalScore", 610,
                    "scores", List.of(Map.of("subjectName", "数学", "score", 120)))));
        }
        data.put("sxpg", Map.of(
                "currentLevel", "L3", "currentLevelName", "主流211/双一流",
                "nextLevel", "L2", "nextLevelName", "中坚985/上游211",
                "defeatedProvincialPercent", 88.5, "recommendedSchools",
                List.of("华南理工大学", "暨南大学", "深圳大学")));
        data.put("xkpt", Map.of("recommendedCombination", "物化生", "majorCoverage", "98.5"));
        data.put("interest", Map.of("careerDream", "医生", "interestedSubjects", "数学,物理"));
        data.put("dysx", Map.of("recommendedPathway", "强基计划+综合评价"));
        data.put("profile", Map.of("hollandCode", "RI", "mbtiType", "INTJ", "careerDream", "科研"));
        data.put("xqzd", Map.of("advantagedSubjects", "数学、物理", "beatPeerPercent", "85%"));
        return data;
    }

    private String currentUsername() {
        String name = com.fkw.common.security.AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    // ============================================================
    //  Request DTO
    // ============================================================

    @Data
    public static class CreateRequest {
        private String module;
        private String agentName;
        private String content;
    }

    @Data
    public static class SaveRequest {
        private String agentCode;
        private String content;
        private Integer revision;
    }

    @Data
    public static class PublishRequest {
        private String baseVersion;
        private Integer revision;
    }

    @Data
    public static class RollbackRequest {
        private String targetVersion;
        private String reason;
    }

    @Data
    public static class CompareRequest {
        private String agentCode;
        /** 草稿新提示词（sysPrompt 正文，不含全局约束） */
        private String content;
        /** 可选：mock 上下文归属模板 */
        private String templateCode;
    }

    @Data
    public static class RenderPreviewRequest {
        private String templateCode;
        private Map<String, Object> previewData;
    }

    @Data
    public static class GlobalConstraintsRequest {
        private String content;
    }
}
