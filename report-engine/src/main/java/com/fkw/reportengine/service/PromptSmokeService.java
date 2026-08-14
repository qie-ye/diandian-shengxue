package com.fkw.reportengine.service;

import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.appscope.agent.PromptResolver;
import com.fkw.reportengine.entity.AgentPromptVersion;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.repository.AgentPromptVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 提示词发布后自动冒烟服务（设计 v1.3 §四.5 / §五，实施计划 §五）。
 *
 * <p><b>职责</b>：验证「生效链路」——publish/rollback 事务提交后异步触发，
 * 用 <b>生效后的发布版</b>（PromptResolver DB 实读 + 缓存失效重装 + 全局约束拼接）渲染
 * 已上线引用模板全集，专抓门禁看不见的问题（DB 写入/种子错误、缓存残留、约束拼接异常）。
 * 输入与 publish 门禁刻意不同，<b>结果不复用</b>。
 *
 * <p><b>断言</b>：无缺失变量 + 双向核对（agent_config outputKey ↔ 模板 ai.* 变量）+ 关键板块非空。
 * <b>WARN 规则 v1</b>：可选板块为空 / 输出长度低于阈值 / 渲染耗时超阈值（硬断言全过 + 非阻断告警 = WARN）。
 * <b>聚合</b>：任一 FAIL → FAIL；无 FAIL 且任一 WARN → WARN；全 PASS → PASS。
 *
 * <p><b>幂等</b>：每次触发生成新 smoke_run_id，仅最新 run 可写结果，旧 run 晚到丢弃。
 * <b>不调真实模型</b>：mock 上下文 + mock ai.* map。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PromptSmokeService {

    private final AgentPromptVersionRepository versionRepository;
    private final TemplateRenderer templateRenderer;
    private final PromptResolver promptResolver;
    private final AgentPromptReferenceService referenceService;
    private final TemplateService templateService;
    private final com.fkw.reportengine.render.MockAiFactory mockAiFactory;

    /** 冒烟状态常量（与 AgentPromptService 一致） */
    public static final String RUNNING = "RUNNING";
    public static final String PASS = "PASS";
    public static final String WARN = "WARN";
    public static final String FAIL = "FAIL";

    /** 输出长度过低阈值（WARN 规则） */
    private static final int MIN_OUTPUT_LENGTH = 20;

    /**
     * 触发冒烟（publish/rollback 后异步调用）。
     *
     * @param agentCode  目标 agent
     * @param versionId  新发布的版本表自增 id
     */
    @Async("auditExecutor")
    public void smoke(String agentCode, Long versionId) {
        try {
            runSmoke(agentCode, versionId);
        } catch (Exception e) {
            log.error("[PromptSmoke] 冒烟执行异常: agent={}, versionId={}, error={}",
                    agentCode, versionId, e.getMessage());
        }
    }

    /**
     * 手动"重新验证"入口（返回新 run_id，供查询）。
     */
    public String resmoke(String agentCode, String version) {
        AgentPromptVersion v = versionRepository.findByAgentCodeAndVersion(agentCode, version)
                .orElseThrow(() -> new com.fkw.common.ApiException(
                        com.fkw.common.ErrorCode.TEMPLATE_VERSION_NOT_FOUND, "version=" + version));
        String runId = markRunning(agentCode, v);
        runSmokeSync(agentCode, v, runId);
        return runId;
    }

    // ============================================================
    //  主流程
    // ============================================================

    private void runSmoke(String agentCode, Long versionId) {
        AgentPromptVersion v = versionRepository.findById(versionId).orElse(null);
        if (v == null || !agentCode.equals(v.getAgentCode())) {
            log.warn("[PromptSmoke] 版本不存在或归属不符: agent={}, versionId={}", agentCode, versionId);
            return;
        }
        String runId = markRunning(agentCode, v);
        runSmokeSync(agentCode, v, runId);
    }

    private String markRunning(String agentCode, AgentPromptVersion v) {
        String runId = UUID.randomUUID().toString().replace("-", "");
        v.setSmokeStatus(RUNNING);
        v.setSmokeRunId(runId);
        versionRepository.save(v);
        return runId;
    }

    private void runSmokeSync(String agentCode, AgentPromptVersion v, String runId) {
        long start = System.currentTimeMillis();
        List<String> failReasons = new ArrayList<>();
        List<String> warnReasons = new ArrayList<>();
        int templateCount = 0;

        // 已上线引用模板全集（online 判定复用 references 逻辑）
        List<Map<String, Object>> refs = referenceService.references(agentCode);
        for (Map<String, Object> ref : refs) {
            boolean online = Boolean.TRUE.equals(ref.get("online"));
            if (!online) continue; // 未上线模板不参与冒烟
            templateCount++;
            String templateCode = (String) ref.get("templateCode");
            try {
                Map<String, Object> issue = smokeOneTemplate(agentCode, templateCode);
                if (issue != null) {
                    if (Boolean.TRUE.equals(issue.get("fatal"))) {
                        failReasons.add(templateCode + ": " + issue.get("msg"));
                        log.warn("[PromptSmoke] {} FAIL: {}", templateCode, issue.get("msg"));
                    } else {
                        warnReasons.add(templateCode + ": " + issue.get("msg"));
                        log.warn("[PromptSmoke] {} WARN: {}", templateCode, issue.get("msg"));
                    }
                }
            } catch (Exception e) {
                failReasons.add(templateCode + ": 渲染异常 " + e.getMessage());
                log.warn("[PromptSmoke] {} 异常: {}", templateCode, e.getMessage());
            }
        }

        long costMs = System.currentTimeMillis() - start;

        // 聚合（设计 §四.5）
        String finalStatus;
        if (templateCount == 0) {
            // 无已上线引用模板：视为 PASS（无验证对象），但记一条说明
            finalStatus = PASS;
            log.info("[PromptSmoke] agent={} 无已上线引用模板，冒烟视为 PASS", agentCode);
        } else if (!failReasons.isEmpty()) {
            finalStatus = FAIL;
        } else if (!warnReasons.isEmpty()) {
            finalStatus = WARN;
        } else {
            finalStatus = PASS;
        }

        // 仅最新 run 可写结果（幂等）
        writeResultIfLatest(agentCode, v, runId, finalStatus, failReasons, warnReasons, costMs);

        log.info("[PromptSmoke] 完成: agent={}, version={}, status={}, templates={}, fails={}, warns={}, cost={}ms",
                agentCode, v.getVersion(), finalStatus, templateCount, failReasons.size(), warnReasons.size(), costMs);
    }

    /**
     * 对单个已上线引用模板执行冒烟。
     *
     * @return null=通过；否则返回 { fatal, msg }（fatal=true → FAIL，false → WARN）
     */
    private Map<String, Object> smokeOneTemplate(String agentCode, String templateCode) {
        ReportTemplate template = templateService.findByCode(templateCode);
        if (template == null) {
            return issue(true, "模板不存在");
        }

        // 生效后发布版：resolver DB 实读（本实例缓存可能仍旧 → 先失效再解析）
        promptResolver.evict(agentCode);
        PromptResolver.ResolvedPrompt resolved = promptResolver.resolve(agentCode);
        if (resolved.content() == null || resolved.content().isBlank()) {
            return issue(true, "解析出空提示词");
        }

        // mock 上下文（含 mock ai.* map：复用 MockAiFactory 对齐真实编排器输出）
        Map<String, Object> data = buildMockContext(templateCode);
        data.put("ai", mockAiFactory.build(templateCode, template.getAgentConfig()));

        // 渲染（StrictUndefined：缺失变量抛异常 → FAIL）
        long renderStart = System.currentTimeMillis();
        String html;
        try {
            html = templateRenderer.render(templateCode, template.getHtmlContent(), data);
        } catch (Exception e) {
            return issue(true, "渲染失败: " + rootMsg(e));
        }
        long renderCost = System.currentTimeMillis() - renderStart;

        List<String> localWarns = new ArrayList<>();

        // 双向核对：agent_config outputKey ↔ 模板 ai.* 变量
        List<String> mismatches = bidirectionalCheck(template, resolved.content());
        if (!mismatches.isEmpty()) {
            // 双向核对失败视为 FAIL（配置与模板不一致）
            return issue(true, "双向核对失败: " + String.join("; ", mismatches));
        }

        // WARN 规则 v1：关键板块非空（mock ai 注入后 html 含 ai 输出）
        if (html == null || html.isBlank()) {
            return issue(true, "渲染结果为空");
        }
        // 可选板块为空 / 输出过短 / 渲染超时 → WARN
        if (renderCost > 5000) {
            localWarns.add("渲染耗时 " + renderCost + "ms 超阈值");
        }
        if (html.length() < 100) {
            localWarns.add("输出过短(" + html.length() + "字符)");
        }

        if (!localWarns.isEmpty()) {
            log.warn("[PromptSmoke] 模板 {} WARN: {}", templateCode, localWarns);
            return issue(false, String.join("; ", localWarns));
        }
        return null;
    }

    // ============================================================
    //  双向核对
    // ============================================================

    /**
     * 双向核对：agent_config 的 outputKey 集合 ⊆ 模板 ai.* 变量集合 且 反之亦然。
     * 用提示词中的 ${ai.xxx} 引用校验模板实际引用的 ai.* 变量。
     */
    private List<String> bidirectionalCheck(ReportTemplate template, String promptContent) {
        List<String> issues = new ArrayList<>();

        AgentConfig cfg = AgentConfig.fromJson(template.getAgentConfig());
        if (cfg == null || cfg.isEmpty()) return issues;

        // agent_config outputKey 集合
        java.util.Set<String> configKeys = new java.util.LinkedHashSet<>();
        for (var spec : cfg.getAgents()) {
            configKeys.add(spec.getOutputKey());
        }

        // 模板 html 中引用的 ${ai.xxx} 变量
        java.util.Set<String> templateAiKeys = new java.util.LinkedHashSet<>();
        if (template.getHtmlContent() != null) {
            Pattern p = Pattern.compile("\\$\\{ai\\.([a-zA-Z_][a-zA-Z0-9_]*)\\}");
            Matcher m = p.matcher(template.getHtmlContent());
            while (m.find()) templateAiKeys.add(m.group(1));
        }

        // 配置有但模板不用的 outputKey（可能多余）
        for (String k : configKeys) {
            if (!templateAiKeys.contains(k)) {
                issues.add("agent_config.outputKey '" + k + "' 模板未引用");
            }
        }
        // 模板引用但配置没有的 ai 键（渲染会缺失）
        for (String k : templateAiKeys) {
            if (!configKeys.contains(k)) {
                issues.add("模板引用 ai." + k + " 但 agent_config 无对应 outputKey");
            }
        }
        return issues;
    }

    // ============================================================
    //  结果写入（幂等）
    // ============================================================

    private void writeResultIfLatest(String agentCode, AgentPromptVersion v, String runId,
                                     String status, List<String> fails, List<String> warns, long costMs) {
        try {
            // 重新读最新状态，若 smoke_run_id 已被更新的 run 覆盖则丢弃本次结果
            AgentPromptVersion latest = versionRepository.findById(v.getId()).orElse(null);
            if (latest == null || !runId.equals(latest.getSmokeRunId())) {
                log.warn("[PromptSmoke] 旧 run 结果丢弃: agent={}, version={}, runId={}（已有更新 run）",
                        agentCode, v.getVersion(), runId);
                return;
            }
            latest.setSmokeStatus(status);
            latest.setSmokeAt(LocalDateTime.now());
            versionRepository.save(latest);
            log.info("[PromptSmoke] 结果写入: agent={}, version={}, status={}, fails={}, warns={}, cost={}ms",
                    agentCode, v.getVersion(), status, fails.size(), warns.size(), costMs);
        } catch (Exception e) {
            log.error("[PromptSmoke] 结果写入失败: agent={}, error={}", agentCode, e.getMessage());
        }
    }

    // ============================================================
    //  mock 上下文（与 playground 一致，playground 与冒烟共用）
    // ============================================================

    private Map<String, Object> buildMockContext(String templateCode) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reportTitle", "冒烟样例报告");
        data.put("studentId", 1L);
        data.put("userId", 1L);
        data.put("level", 1);
        data.put("province", "广东");
        data.put("batch", "本科批");
        data.put("subjectType", "物理类");
        data.put("schoolName", "冒烟样例中学");
        data.put("subjectCombination", "物理+化学+生物");
        data.put("student", Map.of(
                "name", "张同学", "enrollArea", "广东", "grade", "高二",
                "highSchoolName", "冒烟样例中学", "primarySubject", "物理",
                "secondarySubject", "化学,生物", "totalScore", 620,
                "classRank", 5, "gradeRank", 50, "gradeNumber", 800));
        data.put("scores", List.of(Map.of(
                "examName", "期中", "examDate", "2026-05-01", "totalScore", 610,
                "scores", List.of(Map.of("subjectName", "数学", "score", 120)))));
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

    private Map<String, Object> issue(boolean fatal, String msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fatal", fatal);
        m.put("msg", msg);
        return m;
    }

    private String rootMsg(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null) t = t.getCause();
        return t.getMessage();
    }
}
