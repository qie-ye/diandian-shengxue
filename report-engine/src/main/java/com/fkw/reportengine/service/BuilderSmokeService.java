package com.fkw.reportengine.service;

import com.fkw.reportengine.atb.DbComponentDefinitionReader;
import com.fkw.reportengine.atb.render.BuilderRenderService;
import com.fkw.reportengine.atb.render.RenderContext;
import com.fkw.reportengine.entity.AtbTemplateVersion;
import com.fkw.reportengine.entity.AtbTemplateChangeLog;
import com.fkw.reportengine.repository.AtbTemplateChangeLogRepository;
import com.fkw.reportengine.repository.AtbTemplateVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ATB 模板发布后自动冒烟服务（v1.3 §四.5 / API 设计 §3.5 后置语义，对齐 PromptSmokeService）。
 *
 * <p><b>职责</b>：验证「生效链路」——publish/rollback 事务提交后异步触发，
 * 用 <b>生效后的发布版</b>（版本快照 content + 组件定义 DB 实读缓存失效重装）渲染模板自身，
 * 专抓门禁看不见的问题（DB 写入/种子错误、缓存残留）。输入与 publish 门禁刻意不同，<b>结果不复用</b>。
 *
 * <p><b>断言</b>：全组件渲染非 FAIL + agent 必填绑定 data 非空。
 * <b>WARN 规则 v1</b>：可选板块为空 / 渲染耗时超阈值（硬断言全过 + 非阻断告警 = WARN）。
 * <b>聚合</b>：任一 FAIL → FAIL；无 FAIL 且任一 WARN → WARN；全 PASS → PASS。
 *
 * <p><b>幂等</b>：版本行 smoke_run_id 仅最新 run 可写结果，旧 run 晚到丢弃。
 * <b>不调真实模型</b>：mock 上下文 + AgentMockFactory 骨架。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BuilderSmokeService {

    private final AtbTemplateVersionRepository versionRepository;
    private final AtbTemplateChangeLogRepository changeLogRepository;
    private final DbComponentDefinitionReader definitionReader;
    private final BuilderRenderService builderRenderService;
    private final AgentMockFactory agentMockFactory;

    /** 冒烟状态 */
    public static final String RUNNING = "RUNNING";
    public static final String PASS = "PASS";
    public static final String WARN = "WARN";
    public static final String FAIL = "FAIL";

    /** 渲染耗时超阈值（WARN 规则，毫秒） */
    private static final long RENDER_COST_THRESHOLD_MS = 3000;

    /**
     * 触发冒烟（publish/rollback 后异步调用；AuditExecutor 低优先级不阻塞主流程）。
     *
     * @param templateCode 模板编码
     * @param versionId 新发布版本表自增 id
     * @param smokeRunId publish/rollback 事务内生成的 run id（版本行已写）
     */
    @Async("auditExecutor")
    public void smoke(String templateCode, Long versionId, String smokeRunId) {
        try {
            runSmoke(templateCode, versionId, smokeRunId);
        } catch (Exception e) {
            log.error("[BuilderSmoke] 冒烟执行异常: template={}, versionId={}, error={}",
                    templateCode, versionId, String.valueOf(e), e);
        }
    }

    /**
     * 手动"重新验证"入口（同步执行；生成新 run_id 并更新版本行）。
     * 由 AtbTemplateService 路由（templateId 查主表）。
     *
     * @return 本次 run_id
     */
    public String resmoke(Long templateId, String version) {
        AtbTemplateVersion v = versionRepository.findByTemplateIdAndVersion(templateId, version)
                .orElseThrow(() -> new com.fkw.common.ApiException(
                        com.fkw.common.ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "版本不存在: " + version));
        String runId = markRunning(v);
        runSmokeSync(v.getTemplateCode(), v, runId);
        return runId;
    }

    // ============================================================
    //  主流程
    // ============================================================

    private void runSmoke(String templateCode, Long versionId, String smokeRunId) {
        AtbTemplateVersion v = versionRepository.findById(versionId).orElse(null);
        if (v == null) {
            log.warn("[BuilderSmoke] 版本不存在: template={}, versionId={}", templateCode, versionId);
            return;
        }
        String runId = smokeRunId != null ? smokeRunId : markRunning(v);
        runSmokeSync(templateCode, v, runId);
    }

    /** 更新版本行 → RUNNING + 新 run_id */
    private String markRunning(AtbTemplateVersion v) {
        String runId = "run_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        v.setSmokeStatus(RUNNING);
        v.setSmokeRunId(runId);
        versionRepository.save(v);
        return runId;
    }

    private void runSmokeSync(String templateCode, AtbTemplateVersion v, String runId) {
        long start = System.currentTimeMillis();
        List<String> failReasons = new ArrayList<>();
        List<String> warnReasons = new ArrayList<>();

        String content = v.getContent();
        if (content == null || content.isBlank()) {
            failReasons.add("版本快照 content 为空");
        } else {
            try {
                // 生效链路重装：组件定义缓存失效（DB 实读，抓缓存残留）
                evictComponents(v);
                // mock 上下文（不调真实模型；数据空 + agent 骨架）
                Map<String, Object> ai = agentMockFactory.build(content);
                BuilderRenderService.RenderResult r = builderRenderService.render(content,
                        new RenderContext(Map.of(), ai));

                // 断言 1：全组件渲染非 FAIL
                r.components().stream()
                        .filter(c -> "FAIL".equals(c.status()))
                        .forEach(c -> failReasons.add(c.nodeId() + "(" + c.componentCode() + "): " + c.error()));

                // 断言 2：agent 必填绑定 data 非空 —— 整包绑定（无 path）DEGRADED = 必填绑定空（FAIL）
                // 子路径绑定（有 path）DEGRADED = mock 骨架只注入整包、子字段空（骨架局限）→ WARN，真实数据会 OK
                Map<String, String> agentPaths = agentBoundNodePaths(content);
                r.components().stream()
                        .filter(c -> "DEGRADED".equals(c.status())
                                && agentPaths.containsKey(c.nodeId()) && agentPaths.get(c.nodeId()) == null)
                        .forEach(c -> failReasons.add(c.nodeId() + "(" + c.componentCode()
                                + "): agent 整包绑定数据缺失（mock 注入后仍为空）"));

                // WARN 规则 v1：可选板块为空（context 绑定缺数据 = mock 环境正常）/ agent 子路径绑定骨架局限 / 渲染耗时超阈值
                long renderCost = r.elapsedMs();
                if (renderCost > RENDER_COST_THRESHOLD_MS) {
                    warnReasons.add("渲染耗时 " + renderCost + "ms 超阈值 " + RENDER_COST_THRESHOLD_MS + "ms");
                }
                r.components().stream()
                        .filter(c -> "DEGRADED".equals(c.status())
                                && agentPaths.containsKey(c.nodeId()) && agentPaths.get(c.nodeId()) != null)
                        .forEach(c -> warnReasons.add(c.nodeId() + "(" + c.componentCode()
                                + "): agent 子路径绑定 mock 骨架无数据（真实报告注入后正常）"));
                r.components().stream()
                        .filter(c -> "DEGRADED".equals(c.status()) && !agentPaths.containsKey(c.nodeId()))
                        .forEach(c -> warnReasons.add(c.nodeId() + "(" + c.componentCode() + "): 可选板块为空（context 绑定 mock 无数据）"));
                if (r.html() == null || r.html().isBlank()) {
                    warnReasons.add("渲染结果为空");
                }
            } catch (Exception e) {
                failReasons.add("渲染异常: " + String.valueOf(e));
            }
        }

        long costMs = System.currentTimeMillis() - start;

        // 聚合
        String finalStatus;
        if (!failReasons.isEmpty()) {
            finalStatus = FAIL;
        } else if (!warnReasons.isEmpty()) {
            finalStatus = WARN;
        } else {
            finalStatus = PASS;
        }

        // 仅最新 run 可写结果（幂等）
        writeResultIfLatest(v, runId, finalStatus, failReasons, warnReasons, costMs);

        log.info("[BuilderSmoke] 完成: template={}, version={}, status={}, fails={}, warns={}, cost={}ms",
                templateCode, v.getVersion(), finalStatus, failReasons.size(), warnReasons.size(), costMs);
    }

    /** 生效链路重装：按 component_refs 快照逐个失效组件缓存（DB 实读） */
    private void evictComponents(AtbTemplateVersion v) {
        if (v.getComponentRefs() == null || v.getComponentRefs().isBlank()) {
            return;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode arr =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(v.getComponentRefs());
            if (arr.isArray()) {
                arr.forEach(n -> {
                    String code = n.path("componentCode").asText(null);
                    if (code != null && !code.isBlank()) {
                        definitionReader.evictComponent(code);
                    }
                });
            }
        } catch (Exception e) {
            log.warn("[BuilderSmoke] 组件缓存失效失败(非致命): {}", e.getMessage());
        }
    }

    /** 提取 agent 绑定节点 id → dataSource.path（null=整包绑定；断言 2 判级用） */
    private Map<String, String> agentBoundNodePaths(String content) {
        Map<String, String> map = new HashMap<>();
        try {
            com.fasterxml.jackson.databind.JsonNode root =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(content);
            walkAgentNodes(root, map);
        } catch (Exception e) {
            log.warn("[BuilderSmoke] agent 绑定节点解析失败(非致命): {}", e.getMessage());
        }
        return map;
    }

    private void walkAgentNodes(com.fasterxml.jackson.databind.JsonNode n, Map<String, String> map) {
        if (n == null || !n.isObject()) {
            return;
        }
        String nodeId = n.path("id").asText(null);
        com.fasterxml.jackson.databind.JsonNode ds = n.path("dataSource");
        if (nodeId != null && ds.isObject() && "agent".equals(ds.path("type").asText())) {
            com.fasterxml.jackson.databind.JsonNode path = ds.path("path");
            map.put(nodeId, (path.isMissingNode() || path.isNull()) ? null : path.asText());
        }
        com.fasterxml.jackson.databind.JsonNode children = n.path("children");
        if (children.isArray()) {
            children.forEach(c -> walkAgentNodes(c, map));
        }
    }

    /** 幂等写结果：仅当版本行当前 smoke_run_id == 本次 run_id 才写（旧 run 晚到丢弃） */
    private void writeResultIfLatest(AtbTemplateVersion v, String runId, String status,
                                     List<String> fails, List<String> warns, long costMs) {
        AtbTemplateVersion current = versionRepository.findById(v.getId()).orElse(null);
        if (current == null) {
            log.warn("[BuilderSmoke] 版本已不存在，结果丢弃: versionId={}", v.getId());
            return;
        }
        if (!runId.equals(current.getSmokeRunId())) {
            log.warn("[BuilderSmoke] 旧 run 晚到丢弃: versionId={}, current={}, late={}",
                    v.getId(), current.getSmokeRunId(), runId);
            return;
        }
        current.setSmokeStatus(status);
        current.setSmokeAt(LocalDateTime.now());
        versionRepository.save(current);

        // 冒烟结果审计（FAIL 必记；PASS/WARN 记说明）
        if (FAIL.equals(status) || WARN.equals(status)) {
            AtbTemplateChangeLog logEntry = new AtbTemplateChangeLog();
            logEntry.setTemplateId(current.getTemplateId());
            logEntry.setTemplateCode(current.getTemplateCode());
            logEntry.setOperation("PUBLISH");
            logEntry.setToVersion(current.getVersion());
            logEntry.setCreatedVersion(current.getVersion());
            logEntry.setReason("SMOKE_" + status);
            logEntry.setNewValue("smokeRunId=" + runId + "; cost=" + costMs + "ms; fails=" + fails + "; warns=" + warns);
            logEntry.setOperatorName("SYSTEM");
            logEntry.setChangedAt(LocalDateTime.now());
            changeLogRepository.save(logEntry);
        }
    }
}
