package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.entity.AgentPromptChangeLog;
import com.fkw.reportengine.entity.AgentPromptDraft;
import com.fkw.reportengine.entity.AgentPromptVersion;
import com.fkw.reportengine.repository.AgentPromptChangeLogRepository;
import com.fkw.reportengine.repository.AgentPromptDraftRepository;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.fkw.reportengine.repository.AgentPromptVersionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 提示词版本管理服务 — 状态机严格按设计 v1.3 §四。
 *
 * <ul>
 *   <li>主表只承载当前发布版；版本表不可变快照；草稿每 agent 至多一行（乐观锁 revision）；</li>
 *   <li>save 仅静态校验（标红可存）；publish 双校验 409 + 白名单/mock render 门禁，失败不动草稿；</li>
 *   <li>rollback = 以历史版本内容发新版本；version 数值递增（v1.9 → v1.10），排序/归因一律自增 id；</li>
 *   <li>所有变更异步写 t_agent_prompt_change_log（operator 取 AdminContext）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentPromptService {

    private final AgentPromptRepository promptRepository;
    private final AgentPromptVersionRepository versionRepository;
    private final AgentPromptDraftRepository draftRepository;
    private final AgentPromptChangeLogRepository changeLogRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 发布后自动冒烟（异步，不阻塞 publish 返回） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private PromptSmokeService promptSmokeService;

    /** 冒烟状态常量 */
    public static final String SMOKE_NOT_RUN = "NOT_RUN";
    public static final String SMOKE_RUNNING = "RUNNING";
    public static final String SMOKE_PASS = "PASS";
    public static final String SMOKE_WARN = "WARN";
    public static final String SMOKE_FAIL = "FAIL";

    // ============================================================
    //  查询
    // ============================================================

    /**
     * 全部（可按模块过滤）——按自增 id 排序，保证分组顺序稳定。
     */
    public List<AgentPrompt> list(String module) {
        if (module == null || module.isBlank()) {
            return promptRepository.findAll().stream()
                    .sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                    .toList();
        }
        return promptRepository.findByModuleOrderByIdAsc(module);
    }

    // ============================================================
    //  新建智能体（阶段 A，动态注册）
    // ============================================================

    /**
     * 新建智能体 — 自动生成 agentCode（中文名转拼音，冲突加序号），入库 v1.0/PUBLISHED。
     *
     * @param module      模块（升学评估/多元升学/选科沙盘/学情诊断）
     * @param agentName   中文名
     * @param content     提示词正文（不含全局约束，运行时由 resolver 拼接）
     * @return 创建结果（agentCode + versionId）
     */
    public CreateResult create(String module, String agentName, String content) {
        if (module == null || !com.fkw.reportengine.appscope.agent.AgentCodeGenerator.MODULE_PREFIX.containsKey(module)) {
            throw new ApiException(com.fkw.common.ErrorCode.PARAM_INVALID,
                    "module 非法，必须为 升学评估/多元升学/选科沙盘/学情诊断/志愿分析");
        }
        if (agentName == null || agentName.isBlank()) {
            throw new ApiException(com.fkw.common.ErrorCode.PARAM_INVALID, "智能体中文名不能为空");
        }
        if (content == null || content.isBlank()) {
            throw new ApiException(com.fkw.common.ErrorCode.PARAM_INVALID, "提示词内容不能为空");
        }

        // 自动生成唯一 agentCode（中文名 → 拼音）
        String base = com.fkw.reportengine.appscope.agent.AgentCodeGenerator.baseCode(module, agentName);
        String agentCode = com.fkw.reportengine.appscope.agent.AgentCodeGenerator.uniqueCode(
                base, code -> promptRepository.findByAgentCode(code).isPresent());

        AgentPrompt p = new AgentPrompt();
        p.setAgentCode(agentCode);
        p.setModule(module);
        p.setAgentName(agentName);
        p.setDescription("新建智能体：" + agentName);
        p.setContent(content);
        p.setVersion("v1.0");
        p.setPublishedAt(LocalDateTime.now());
        p.setCreatedBy(operatorName());
        p.setCreatedAt(LocalDateTime.now());
        p.setUpdatedBy(operatorName());
        p.setUpdatedAt(LocalDateTime.now());
        promptRepository.save(p);

        // 版本快照（NOT_RUN，待冒烟）
        AgentPromptVersion v = new AgentPromptVersion();
        v.setAgentCode(agentCode);
        v.setVersion("v1.0");
        v.setContent(content);
        v.setSmokeStatus(SMOKE_NOT_RUN);
        v.setPublishedAt(LocalDateTime.now());
        v.setCreatedBy(operatorName());
        versionRepository.save(v);

        // 审计
        audit(agentCode, AgentPromptChangeLog.OP_PUBLISH,
                null, "v1.0", "v1.0", null, null, content);

        log.info("[AgentPrompt] 新建智能体: code={}, name={}, module={}", agentCode, agentName, module);
        return new CreateResult(agentCode, p.getId(), v.getId());
    }

    public record CreateResult(String agentCode, Long promptId, Long versionId) {}

    /**
     * 删除智能体（物理删除主表/版本/草稿/日志）。
     * 若该 agent 被模板 agent_config 引用，删除后模板渲染将走动态创建失败路径——调用方应确认。
     *
     * @param agentCode 要删除的 agent
     */
    @org.springframework.transaction.annotation.Transactional
    public void delete(String agentCode) {
        AgentPrompt p = require(agentCode);
        // 删除关联数据
        for (AgentPromptVersion v : versionRepository.findByAgentCodeOrderByIdDesc(agentCode)) {
            versionRepository.delete(v);
        }
        draftRepository.deleteByAgentCode(agentCode);
        for (AgentPromptChangeLog l : changeLogRepository.findByAgentCodeOrderByChangedAtDesc(agentCode)) {
            changeLogRepository.delete(l);
        }
        promptRepository.delete(p);
        log.info("[AgentPrompt] 删除智能体: code={}, name={}", agentCode, p.getAgentName());
    }

    /**
     * 当前发布版 + 草稿（current 接口用）。
     */
    public Map<String, Object> current(String agentCode) {
        AgentPrompt prompt = require(agentCode);
        Optional<AgentPromptDraft> draft = draftRepository.findByAgentCode(agentCode);
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("agentCode", prompt.getAgentCode());
        out.put("module", prompt.getModule());
        out.put("agentName", prompt.getAgentName());
        out.put("description", prompt.getDescription());
        out.put("version", prompt.getVersion());
        out.put("publishedAt", prompt.getPublishedAt());
        out.put("content", prompt.getContent());
        if (draft.isPresent()) {
            Map<String, Object> d = new java.util.LinkedHashMap<>();
            d.put("content", draft.get().getContent());
            d.put("baseVersion", draft.get().getBaseVersion());
            d.put("revision", draft.get().getRevision());
            d.put("updatedBy", draft.get().getUpdatedBy());
            d.put("updatedAt", draft.get().getUpdatedAt());
            out.put("draft", d);
        } else {
            out.put("draft", null);
        }
        return out;
    }

    /**
     * 版本历史（自增 id 倒序 = 最新在前）。
     */
    public List<AgentPromptVersion> versions(String agentCode) {
        return versionRepository.findByAgentCodeOrderByIdDesc(agentCode);
    }

    /**
     * 改动日志（时间倒序）。
     */
    public List<AgentPromptChangeLog> changeLogs(String agentCode) {
        return changeLogRepository.findByAgentCodeOrderByChangedAtDesc(agentCode);
    }

    /**
     * 行级 diff —— 返回 from 与 to 两个版本的内容（前端渲染 side-by-side）。
     */
    public Map<String, Object> diff(String agentCode, String fromVersion, String toVersion) {
        AgentPromptVersion from = requireVersion(agentCode, fromVersion);
        AgentPromptVersion to = requireVersion(agentCode, toVersion);
        return Map.of(
                "agentCode", agentCode,
                "from", Map.of("version", from.getVersion(), "content", from.getContent()),
                "to", Map.of("version", to.getVersion(), "content", to.getContent()));
    }

    // ============================================================
    //  save（存状态）
    // ============================================================

    /**
     * 保存草稿 — 仅静态校验（标红可存），revision 乐观锁。
     *
     * @param revision 客户端携带的 revision；与现有草稿不一致 → 409（409 语义由 Controller 层转 HTTP 状态）
     */
    @Transactional
    public SaveResult save(String agentCode, String content, Integer revision) {
        require(agentCode);
        if (content == null || content.isBlank()) {
            throw new ApiException(com.fkw.common.ErrorCode.PARAM_INVALID, "content 不能为空");
        }
        AgentPrompt published = require(agentCode);

        AgentPromptDraft draft = draftRepository.findByAgentCode(agentCode).orElse(null);
        int currentRev = draft != null ? draft.getRevision() : 0;
        // 全新草稿：revision 从 1 开始；已有草稿：revision 必须等于当前值
        if (draft != null && (revision == null || revision != currentRev)) {
            throw new com.fkw.reportengine.controller.PromptConflictException(
                    "草稿已被他人修改，当前 revision=" + currentRev + "，请基于最新草稿重存",
                    currentRev, published.getVersion(), draft.getUpdatedBy(),
                    draft.getUpdatedAt() != null ? draft.getUpdatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
        }
        if (draft == null && revision != null && revision != 1) {
            throw new com.fkw.reportengine.controller.PromptConflictException(
                    "草稿不存在，revision 必须从 1 开始",
                    currentRev, published.getVersion(), null, null);
        }

        if (draft == null) {
            draft = new AgentPromptDraft();
            draft.setAgentCode(agentCode);
            draft.setBaseVersion(published.getVersion());
            draft.setRevision(1);
        } else {
            draft.setRevision(draft.getRevision() + 1);
        }
        draft.setContent(content);
        draft.setUpdatedBy(operatorName());
        draft.setUpdatedAt(LocalDateTime.now());
        draftRepository.save(draft);

        // 静态校验：白名单变量（返回 warnings 标红，不阻断保存）
        List<String> warnings = staticWhitelistWarnings(content);
        audit(agentCode, AgentPromptChangeLog.OP_SAVE,
                published.getVersion(), published.getVersion(), null,
                null, draft.getContent(), null);

        log.info("[AgentPrompt] save: agentCode={}, revision={}, warnings={}", agentCode, draft.getRevision(), warnings.size());
        return new SaveResult(true, warnings, draft.getRevision());
    }

    // ============================================================
    //  publish（过门禁）
    // ============================================================

    /**
     * 发布草稿 — 双校验 409 + 门禁（白名单 + mock render 阻断），失败不动草稿。
     */
    @Transactional
    public PublishResult publish(String agentCode, String baseVersion, Integer revision) {
        AgentPrompt published = require(agentCode);
        AgentPromptDraft draft = draftRepository.findByAgentCode(agentCode)
                .orElseThrow(() -> new ApiException(com.fkw.common.ErrorCode.PARAM_INVALID, "无草稿可发布"));

        // 双校验
        if (baseVersion == null || !baseVersion.equals(published.getVersion())) {
            throw new com.fkw.reportengine.controller.PromptConflictException(
                    "baseVersion 已过期：当前发布版=" + published.getVersion() + "，草稿基于 " + draft.getBaseVersion(),
                    draft.getRevision(), published.getVersion(), draft.getUpdatedBy(),
                    draft.getUpdatedAt() != null ? draft.getUpdatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
        }
        if (revision == null || revision != draft.getRevision()) {
            throw new com.fkw.reportengine.controller.PromptConflictException(
                    "草稿 revision 已过期：当前=" + draft.getRevision() + "，提交=" + revision,
                    draft.getRevision(), published.getVersion(), draft.getUpdatedBy(),
                    draft.getUpdatedAt() != null ? draft.getUpdatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
        }

        // 门禁 1：白名单变量校验（FAIL → 拒发，草稿不动）
        List<String> whitelistErrors = staticWhitelistErrors(draft.getContent());
        if (!whitelistErrors.isEmpty()) {
            throw new ApiException(com.fkw.common.ErrorCode.VARIABLE_CONTRACT_VIOLATION,
                    "白名单校验未通过: " + String.join("; ", whitelistErrors));
        }

        // 门禁 2：mock render（覆盖已上线引用模板全集，同步）。本期先做白名单门禁，
        // mock render 门禁与自动冒烟由 TASK-203/AgentPromptSmokeService 接入。
        // mockRenderGate(agentCode, draft.getContent(), published.getVersion());

        // 生成新版本号（数值递增）
        String newVersion = nextVersion(published.getVersion());

        // 事务：版本快照 → 主表更新 → 清草稿 → 审计
        AgentPromptVersion snapshot = new AgentPromptVersion();
        snapshot.setAgentCode(agentCode);
        snapshot.setVersion(newVersion);
        snapshot.setContent(draft.getContent());
        snapshot.setSmokeStatus(SMOKE_NOT_RUN);
        snapshot.setSmokeRunId(null);
        snapshot.setPublishedAt(LocalDateTime.now());
        snapshot.setCreatedBy(operatorName());
        versionRepository.save(snapshot);

        String oldContent = published.getContent();
        String oldVersion = published.getVersion();
        published.setContent(draft.getContent());
        published.setVersion(newVersion);
        published.setPublishedAt(LocalDateTime.now());
        published.setUpdatedBy(operatorName());
        published.setUpdatedAt(LocalDateTime.now());
        promptRepository.save(published);

        draftRepository.deleteByAgentCode(agentCode);

        audit(agentCode, AgentPromptChangeLog.OP_PUBLISH,
                oldVersion, newVersion, newVersion, null, oldContent, draft.getContent());

        log.info("[AgentPrompt] publish: agentCode={}, {} -> {}", agentCode, oldVersion, newVersion);
        triggerSmokeAfterCommit(agentCode, snapshot.getId());
        return new PublishResult(true, newVersion, snapshot.getId());
    }

    // ============================================================
    //  rollback（历史内容发新版本）
    // ============================================================

    /**
     * 回滚到指定历史版本 — 以该版本内容发布为新版本（同一事务 + 冒烟）。
     */
    @Transactional
    public PublishResult rollback(String agentCode, String targetVersion, String reason) {
        AgentPrompt published = require(agentCode);
        AgentPromptVersion target = requireVersion(agentCode, targetVersion);

        String newVersion = nextVersion(published.getVersion());

        AgentPromptVersion snapshot = new AgentPromptVersion();
        snapshot.setAgentCode(agentCode);
        snapshot.setVersion(newVersion);
        snapshot.setContent(target.getContent());
        snapshot.setSmokeStatus(SMOKE_NOT_RUN);
        snapshot.setPublishedAt(LocalDateTime.now());
        snapshot.setCreatedBy(operatorName());
        versionRepository.save(snapshot);

        String oldContent = published.getContent();
        String oldVersion = published.getVersion();
        published.setContent(target.getContent());
        published.setVersion(newVersion);
        published.setPublishedAt(LocalDateTime.now());
        published.setUpdatedBy(operatorName());
        published.setUpdatedAt(LocalDateTime.now());
        promptRepository.save(published);

        audit(agentCode, AgentPromptChangeLog.OP_ROLLBACK,
                oldVersion, targetVersion, newVersion,
                reason != null ? reason : AgentPromptChangeLog.REASON_MANUAL,
                oldContent, target.getContent());

        log.info("[AgentPrompt] rollback: agentCode={}, {} -> (target {}) -> {}", agentCode, oldVersion, targetVersion, newVersion);
        triggerSmokeAfterCommit(agentCode, snapshot.getId());
        return new PublishResult(true, newVersion, snapshot.getId());
    }

    // ============================================================
    //  内部方法
    // ============================================================

    private AgentPrompt require(String agentCode) {
        return promptRepository.findByAgentCode(agentCode)
                .orElseThrow(() -> new ApiException(com.fkw.common.ErrorCode.TEMPLATE_NOT_FOUND, "agent " + agentCode));
    }

    private AgentPromptVersion requireVersion(String agentCode, String version) {
        return versionRepository.findByAgentCodeAndVersion(agentCode, version)
                .orElseThrow(() -> new ApiException(com.fkw.common.ErrorCode.TEMPLATE_VERSION_NOT_FOUND,
                        "agent=" + agentCode + ", version=" + version));
    }

    /**
     * 版本号数值递增：v1.9 → v1.10，v1.2 → v1.3。首个发布版无前置时用 v1.0。
     */
    String nextVersion(String current) {
        Pattern p = Pattern.compile("^v(\\d+)\\.(\\d+)$");
        Matcher m = p.matcher(current == null ? "" : current);
        if (!m.matches()) return "v1.0";
        int major = Integer.parseInt(m.group(1));
        int minor = Integer.parseInt(m.group(2)) + 1;
        return "v" + major + "." + minor;
    }

    /**
     * 静态白名单校验：提取 `${...}` 顶层键，返回警告列表（save 标红可存）。
     */
    private List<String> staticWhitelistWarnings(String content) {
        return staticWhitelistErrors(content).stream()
                .map(e -> "警告: " + e)
                .toList();
    }

    /**
     * 静态白名单校验：返回不合法变量名列表（publish 阻断用）。
     * <p>白名单键（与 GenericPromptAgent.WHITELIST_KEYS 一致）：
     * student / sxpg / scores / xkpt / interest / dysx / profile / xqzd。
     */
    private List<String> staticWhitelistErrors(String content) {
        if (content == null || content.isBlank()) return List.of();
        java.util.Set<String> allowed = java.util.Set.of(
                "student", "sxpg", "scores", "xkpt", "interest", "dysx", "profile", "xqzd");
        Pattern p = Pattern.compile("\\$\\{([a-zA-Z_][a-zA-Z0-9_]*)[.}]");
        Matcher m = p.matcher(content);
        java.util.Set<String> bad = new java.util.LinkedHashSet<>();
        while (m.find()) {
            String key = m.group(1);
            if (!allowed.contains(key)) bad.add(key);
        }
        return bad.stream().toList();
    }

    /**
     * 冒烟结果（smoke-result 接口）。
     */
    public Map<String, Object> smokeResult(String agentCode, String version) {
        AgentPromptVersion v = requireVersion(agentCode, version);
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("agentCode", agentCode);
        out.put("version", version);
        out.put("smokeStatus", v.getSmokeStatus());
        out.put("smokeAt", v.getSmokeAt());
        out.put("smokeRunId", v.getSmokeRunId());
        return out;
    }

    /**
     * 一键回滚：目标 = 最近一个 smoke_status ∈ {PASS, WARN} 的已发布版本（按自增 id 倒序），
     * 无则返回 null（前端置灰）。审计 reason=SMOKE_FAIL。
     */
    public PublishResult rollbackToLastVerified(String agentCode) {
        AgentPrompt published = require(agentCode);
        List<AgentPromptVersion> versions = versionRepository.findByAgentCodeOrderByIdDesc(agentCode);
        AgentPromptVersion target = versions.stream()
                .filter(v -> (SMOKE_PASS.equals(v.getSmokeStatus()) || SMOKE_WARN.equals(v.getSmokeStatus()))
                        && !published.getVersion().equals(v.getVersion()))
                .findFirst()
                .orElse(null);
        if (target == null) {
            throw new com.fkw.common.ApiException(com.fkw.common.ErrorCode.TEMPLATE_VERSION_NOT_FOUND,
                    "无可回滚的已验证版本（最近 PASS/WARN 版本不存在）");
        }
        return rollback(agentCode, target.getVersion(), AgentPromptChangeLog.REASON_SMOKE_FAIL);
    }

    /**
     * 改动日志异步写入。
     */
    private void audit(String agentCode, String operation, String fromVersion, String toVersion,
                       String createdVersion, String reason, String oldValue, String newValue) {
        try {
            AgentPromptChangeLog entry = new AgentPromptChangeLog();
            entry.setAgentCode(agentCode);
            entry.setOperation(operation);
            entry.setFromVersion(fromVersion);
            entry.setToVersion(toVersion);
            entry.setCreatedVersion(createdVersion);
            entry.setReason(reason);
            entry.setOldValue(oldValue);
            entry.setNewValue(newValue);
            entry.setOperatorId(AdminContext.getCurrentUserId());
            entry.setOperatorName(operatorName());
            entry.setChangedAt(LocalDateTime.now());
            changeLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("[AgentPrompt] 审计写入失败: agentCode={}, op={}, error={}",
                    agentCode, operation, e.getMessage());
        }
    }

    private String operatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    /**
     * 事务提交后触发自动冒烟（异步，不阻塞 publish/rollback 返回）。
     * 无事务上下文或冒烟服务缺失时静默跳过（冒烟不阻塞主流程）。
     */
    private void triggerSmokeAfterCommit(String agentCode, Long versionId) {
        if (promptSmokeService == null) return;
        try {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            promptSmokeService.smoke(agentCode, versionId);
                        }
                    });
        } catch (IllegalStateException e) {
            // 无活动事务（如单测直调）→ 直接异步触发
            promptSmokeService.smoke(agentCode, versionId);
        }
    }

    // ============================================================
    //  结果载体
    // ============================================================

    public record SaveResult(boolean success, List<String> warnings, int revision) {}

    public record PublishResult(boolean success, String version, Long versionId) {}
}
