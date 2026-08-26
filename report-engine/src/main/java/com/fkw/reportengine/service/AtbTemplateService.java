package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.atb.AgentConfigDeriver;
import com.fkw.reportengine.atb.AtbDataAssembler;
import com.fkw.reportengine.atb.AtbValidation;
import com.fkw.reportengine.atb.ComponentRefDeriver;
import com.fkw.reportengine.atb.ComponentTreeValidator;
import com.fkw.reportengine.atb.DbComponentDefinitionReader;
import com.fkw.reportengine.atb.VersionUtil;
import com.fkw.reportengine.atb.render.BuilderRenderService;
import com.fkw.reportengine.atb.render.RenderContext;
import com.fkw.reportengine.controller.BuilderConflictException;
import com.fkw.reportengine.entity.AtbComponentDefinitionVersion;
import com.fkw.reportengine.entity.AtbTemplate;
import com.fkw.reportengine.entity.AtbTemplateChangeLog;
import com.fkw.reportengine.entity.AtbTemplateDraft;
import com.fkw.reportengine.entity.AtbTemplateVersion;
import com.fkw.reportengine.entity.AtbComponentRef;
import com.fkw.reportengine.repository.AtbComponentDefinitionVersionRepository;
import com.fkw.reportengine.repository.AtbComponentRefRepository;
import com.fkw.reportengine.repository.AtbTemplateChangeLogRepository;
import com.fkw.reportengine.repository.AtbTemplateDraftRepository;
import com.fkw.reportengine.repository.AtbTemplateRepository;
import com.fkw.reportengine.repository.AtbTemplateVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * ATB 模板域服务 — 状态机严格按数据库设计 §8（v1.3 §四同构）。
 *
 * <ul>
 *   <li>save：树硬校验 11007 拒存 / 软错误标红可存；revision 409；同事务重建 ref 草稿行 + 审计 SAVE；</li>
 *   <li>publish：双校验 409 / 无草稿 400 / 门禁四项（树硬+软清零 / 引用组件全发布 / mock render）→ 11005 + gateResults
 *       → 事务六步（版本快照 NOT_RUN+smoke_run_id+component_refs → 主表更新 content/agent_config/status/version
 *       → 清草稿 → 重建 ref 版本行 → 失效缓存 → 审计 PUBLISH）；</li>
 *   <li>rollback：最近 PASS/WARN（无则 11006）→ 以 target content 走同一 publish 事务 + 冒烟；审计 ROLLBACK；</li>
 *   <li>offline：status=2 + 失效缓存。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AtbTemplateService {

    private final AtbTemplateRepository templateRepository;
    private final AtbTemplateDraftRepository draftRepository;
    private final AtbTemplateVersionRepository versionRepository;
    private final AtbTemplateChangeLogRepository changeLogRepository;
    private final AtbComponentRefRepository refRepository;
    private final AtbComponentDefinitionVersionRepository componentVersionRepository;
    private final DbComponentDefinitionReader definitionReader;
    private final BuilderRenderService builderRenderService;

    private final ComponentTreeValidator treeValidator;
    private final AgentConfigDeriver agentConfigDeriver = new AgentConfigDeriver();
    private final ComponentRefDeriver componentRefDeriver = new ComponentRefDeriver();
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** 冒烟工厂（preview/门禁 mock 注入；字段注入避免构造器签名破坏） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AgentMockFactory agentMockFactory;

    /** 数据源装配器（T5-2：执行 data_source_config REMOTE → 硬数据进 data；字段注入避免构造器签名破坏） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AtbDataAssembler atbDataAssembler;

    /** 发布后异步冒烟（B205；字段注入避免构造器签名破坏与循环依赖） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private BuilderSmokeService builderSmokeService;

    private static final String EMPTY_TREE = "{\"type\":\"page\",\"props\":{\"width\":750},\"children\":[]}";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ============================================================
    //  #6 新建模板
    // ============================================================

    /**
     * 新建模板 — 生成初始空树（status=0，无版本快照）。
     *
     * @param templateCode 模板编码
     * @param templateName 模板名
     * @param category 分类
     */
    @Transactional
    public AtbTemplate create(String templateCode, String templateName, String category) {
        if (templateCode == null || !templateCode.matches("^[a-z][a-z0-9_]*$")) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "templateCode 非法（^[a-z][a-z0-9_]*$）");
        }
        if (templateRepository.existsByTemplateCode(templateCode)) {
            throw new ApiException(ErrorCode.BUILDER_TEMPLATE_CODE_EXISTS, "模板编码已存在: " + templateCode);
        }
        AtbTemplate t = new AtbTemplate();
        t.setTemplateCode(templateCode);
        t.setTemplateName(templateName);
        t.setCategory(category);
        t.setContent(EMPTY_TREE);
        t.setStatus(0);
        t.setVersion("v1.0");
        t.setCreatedBy(operatorName());
        t.setCreatedAt(LocalDateTime.now());
        t.setUpdatedBy(operatorName());
        t.setUpdatedAt(LocalDateTime.now());
        templateRepository.save(t);
        return t;
    }

    /**
     * 复制模板为新模板 — 源模板（主表发布版 + 草稿）内容复制到新编码；状态未发布。
     * @param sourceCode 源模板编码
     * @param newCode 新模板编码
     * @param newName 新模板名（缺省用源名 + 副本）
     */
    @Transactional
    public AtbTemplate copy(String sourceCode, String newCode, String newName) {
        AtbTemplate src = templateRepository.findByTemplateCode(sourceCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在: " + sourceCode));
        if (newCode == null || !newCode.matches("^[a-z][a-z0-9_]*$")) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "templateCode 非法（^[a-z][a-z0-9_]*$）");
        }
        if (templateRepository.existsByTemplateCode(newCode)) {
            throw new ApiException(ErrorCode.BUILDER_TEMPLATE_CODE_EXISTS, "模板编码已存在: " + newCode);
        }
        AtbTemplate t = new AtbTemplate();
        t.setTemplateCode(newCode);
        t.setTemplateName(newName != null && !newName.isBlank() ? newName : src.getTemplateName() + "-副本");
        t.setCategory(src.getCategory());
        t.setContent(src.getContent());
        t.setStatus(0);
        t.setVersion("v1.0");
        t.setCreatedBy(operatorName());
        t.setCreatedAt(LocalDateTime.now());
        t.setUpdatedBy(operatorName());
        t.setUpdatedAt(LocalDateTime.now());
        templateRepository.save(t);
        // 复制草稿（若有）
        draftRepository.findByTemplateId(src.getId()).ifPresent(d -> {
            AtbTemplateDraft nd = new AtbTemplateDraft();
            nd.setTemplateId(t.getId());
            nd.setContent(d.getContent());
            nd.setBaseVersion("v1.0");
            nd.setRevision(1);
            nd.setUpdatedBy(operatorName());
            nd.setUpdatedAt(LocalDateTime.now());
            draftRepository.save(nd);
        });
        return t;
    }

    /** 删除模板 — 主表 + 草稿 + 版本快照 + 引用 + 改动日志（级联清理，已发布模板也允许删，运营自主决定） */
    @Transactional
    public void delete(String templateCode) {
        AtbTemplate t = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在: " + templateCode));
        Long tid = t.getId();
        draftRepository.deleteByTemplateId(tid);
        versionRepository.deleteByTemplateId(tid);
        refRepository.deleteByTemplateId(tid);
        changeLogRepository.deleteByTemplateId(tid);
        templateRepository.delete(t);
    }

    // ============================================================
    //  #2 保存模板（存状态，不过门禁）
    // ============================================================

    /**
     * 保存模板草稿。
     *
     * @param templateCode 模板编码
     * @param name 可选：同步主表名
     * @param content Component Tree JSON
     * @param revision 乐观锁（首存 0 或当前草稿 revision；不匹配 → 409）
     * @return 保存结果（baseVersion/revision/derivedAgentConfig/validation）
     */
    @Transactional
    public SaveResult save(String templateCode, String name, String content, Integer revision) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在: " + templateCode));

        // 树校验：硬错误拒绝保存；软错误标红可存
        AtbValidation validation = treeValidator.validate(content);
        if (validation.hasHard()) {
            // 11007 明细透出（API 设计 §3.2：拒绝保存时携带错误明细，前端 toast 直接定位节点）
            List<AtbValidation.Issue> hard = validation.hard();
            String detail = hard.stream().limit(3).map(AtbValidation.Issue::toString)
                    .collect(java.util.stream.Collectors.joining("；"));
            if (hard.size() > 3) detail += "；等 " + hard.size() + " 处硬错误";
            throw new ApiException(ErrorCode.BUILDER_TREE_INVALID, "拒绝保存 — " + detail);
        }

        AtbTemplateDraft draft = draftRepository.findByTemplateId(main.getId()).orElse(null);
        int currentRev = draft != null && draft.getRevision() != null ? draft.getRevision() : 0;
        int sentRev = revision == null ? -1 : revision;
        boolean firstSave = sentRev == 0 || draft == null;
        if (!firstSave && sentRev != currentRev) {
            throw conflict(main, draft, "草稿已被他人更新，请基于最新版本重试");
        }
        int newRev = firstSave && draft == null ? 1 : currentRev + 1;
        if (draft == null) {
            draft = new AtbTemplateDraft();
            draft.setTemplateId(main.getId());
            draft.setBaseVersion(main.getVersion());
        }
        draft.setContent(content);
        draft.setRevision(newRev);
        draft.setUpdatedBy(operatorName());
        draft.setUpdatedAt(LocalDateTime.now());
        draftRepository.save(draft);

        if (name != null && !name.isBlank() && !name.equals(main.getTemplateName())) {
            main.setTemplateName(name);
            main.setUpdatedBy(operatorName());
            main.setUpdatedAt(LocalDateTime.now());
            templateRepository.save(main);
        }

        // 同事务重建 ref 草稿行（version_id IS NULL）
        rebuildRefs(main.getId(), null, content);
        audit(main.getId(), templateCode, "SAVE", main.getVersion(), null, null, null, content);

        return new SaveResult(templateCode, main.getVersion(), newRev, agentConfigDeriver.derive(content), validation);
    }

    /** #10 dry-run 校验（不落库，AI 生成物沙盒同入口） */
    public AtbValidation validate(String templateCode, String content) {
        if (!templateRepository.existsByTemplateCode(templateCode)) {
            throw new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在: " + templateCode);
        }
        return treeValidator.validate(content);
    }

    /** 页面级主题列表（t_report_theme 启用主题；编辑器主题下拉数据源，Schema §七） */
    public List<Map<String, Object>> listThemes() {
        return jdbcTemplate.queryForList(
                "SELECT id, theme_code AS code, theme_name AS name FROM t_report_theme WHERE is_active = 1 ORDER BY id");
    }

    // ============================================================
    //  #5 发布（门禁 + 事务）
    // ============================================================

    /**
     * 发布模板 — 双校验 409 / 无草稿 400 / 门禁四项 FAIL → 11005（草稿完全不变）/ 成功事务六步。
     *
     * @param templateCode 模板编码
     * @param baseVersion 草稿基于的发布版本（≠ 主表 → 409）
     * @param revision 草稿 revision（≠ → 409）
     * @return 发布结果（version/smokeRunId/publishedAt/gateResults）
     */
    @Transactional
    public PublishResult publish(String templateCode, String baseVersion, Integer revision) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        AtbTemplateDraft draft = draftRepository.findByTemplateId(main.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.PARAM_INVALID, "无草稿，发布拒绝（请先保存）"));

        // 双校验 409
        if (!main.getVersion().equals(baseVersion)) {
            throw conflict(main, draft, "草稿基于的发布版本已过期（当前 " + main.getVersion() + "）");
        }
        int sentRev = revision == null ? -1 : revision;
        if (sentRev != draft.getRevision()) {
            throw conflict(main, draft, "草稿 revision 不匹配（当前 " + draft.getRevision() + "）");
        }

        // 门禁（同步）：树硬校验 + 软清零 + mock render → FAIL 拒发
        GateResult gate = evaluateGate(draft.getContent());
        if (!gate.passed()) {
            // 门禁失败：草稿完全不变（revision 不增、内容保留、不清草稿、无新版本）
            audit(main.getId(), templateCode, "PUBLISH", main.getVersion(), null, null, "GATE_FAIL", draft.getContent());
            throw new ApiException(ErrorCode.BUILDER_GATEWAY_FAIL, "发布门禁未通过");
        }

        // 事务：版本快照 → 主表 → 清草稿 → 重建 ref 版本行 → 失效缓存 → 审计
        String newVersion = VersionUtil.nextVersion(main.getVersion());
        String derivedAgentConfig = agentConfigDeriver.derive(draft.getContent());
        String smokeRunId = "run_" + UUID.randomUUID().toString().substring(0, 12);

        AtbTemplateVersion snapshot = new AtbTemplateVersion();
        snapshot.setTemplateId(main.getId());
        snapshot.setTemplateCode(templateCode);
        snapshot.setVersion(newVersion);
        snapshot.setContent(draft.getContent());
        snapshot.setComponentRefs(buildComponentRefs(draft.getContent()));
        snapshot.setAgentConfig(derivedAgentConfig);
        snapshot.setSmokeStatus("NOT_RUN");
        snapshot.setSmokeRunId(smokeRunId);
        snapshot.setPublishedAt(LocalDateTime.now());
        snapshot.setCreatedBy(operatorName());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);

        main.setContent(draft.getContent());
        main.setAgentConfig(derivedAgentConfig);
        main.setStatus(1);
        main.setVersion(newVersion);
        main.setPublishedAt(LocalDateTime.now());
        main.setUpdatedBy(operatorName());
        main.setUpdatedAt(LocalDateTime.now());
        templateRepository.save(main);

        draftRepository.deleteByTemplateId(main.getId());
        rebuildRefs(main.getId(), snapshot.getId(), draft.getContent());
        evictTemplateCache(templateCode);

        audit(main.getId(), templateCode, "PUBLISH", main.getVersion(), newVersion, newVersion, null, draft.getContent());

        // B205：发布后异步冒烟（生效链路验证，不阻塞主流程）
        // 必须在事务提交后触发（afterCommit），否则异步线程可能读不到未提交的版本行 → 冒烟永不落结果
        triggerSmokeAfterCommit(templateCode, snapshot.getId(), smokeRunId);
        return new PublishResult(templateCode, newVersion, smokeRunId, LocalDateTime.now(), gate);
    }

    /** #11 门禁预检（dry-run，不落库不改状态；与 publish 共用同一门禁方法） */
    public GateResult publishGate(String templateCode) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        AtbTemplateDraft draft = draftRepository.findByTemplateId(main.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.PARAM_INVALID, "无草稿，无门禁可评估"));
        return evaluateGate(draft.getContent());
    }

    /** 门禁四项：树硬校验（含引用组件全发布）/ 软清零 / mock render 全组件非 FAIL */
    private GateResult evaluateGate(String content) {
        List<GateItem> items = new ArrayList<>();
        AtbValidation validation = treeValidator.validate(content);
        if (validation.hasHard()) {
            items.add(new GateItem("TREE_HARD", "FAIL", "树硬校验失败: " + validation.hard()));
        } else if (validation.hasSoft()) {
            items.add(new GateItem("SOFT", "FAIL", "软校验未清零: " + validation.soft()));
        } else {
            items.add(new GateItem("TREE", "PASS", "树校验通过（硬+软清零）"));
        }
        if (validation.hasHard() || validation.hasSoft()) {
            return new GateResult(false, items);
        }
        // mock render：草稿树 + agent mock 渲染，全部组件非 FAIL
        RenderContext mockCtx = buildMockContext(content);
        BuilderRenderService.RenderResult r = builderRenderService.render(content, mockCtx);
        List<String> failures = r.components().stream()
                .filter(c -> "FAIL".equals(c.status()))
                .map(c -> c.nodeId() + "(" + c.componentCode() + "):" + c.error())
                .toList();
        if (!failures.isEmpty()) {
            items.add(new GateItem("MOCK_RENDER", "FAIL", "mock 渲染失败组件: " + failures));
            return new GateResult(false, items);
        }
        items.add(new GateItem("MOCK_RENDER", "PASS", "mock 渲染全组件 OK"));
        return new GateResult(true, items);
    }

    // ============================================================
    //  #12 回滚 / #14 下线
    // ============================================================

    /**
     * 一键回滚 — targetVersion 缺省 = 最近 smoke_status ∈ {PASS, WARN}（按自增 id 倒序）；
     * 无已验证版本 → 11006（前端置灰）。
     */
    @Transactional
    public PublishResult rollback(String templateCode, String targetVersion, String reason) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));

        AtbTemplateVersion target;
        if (targetVersion == null || targetVersion.isBlank()) {
            target = versionRepository.findLatestVerified(main.getId())
                    .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_NO_ROLLBACK_TARGET,
                            "无可回滚的已验证版本，请在时间线手动处理"));
        } else {
            target = versionRepository.findByTemplateIdAndVersion(main.getId(), targetVersion)
                    .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "目标版本不存在"));
        }

        // 以 target content 走同一 publish 事务 + 冒烟
        String newVersion = VersionUtil.nextVersion(main.getVersion());
        String derivedAgentConfig = agentConfigDeriver.derive(target.getContent());
        String smokeRunId = "run_" + UUID.randomUUID().toString().substring(0, 12);

        AtbTemplateVersion snapshot = new AtbTemplateVersion();
        snapshot.setTemplateId(main.getId());
        snapshot.setTemplateCode(templateCode);
        snapshot.setVersion(newVersion);
        snapshot.setContent(target.getContent());
        snapshot.setComponentRefs(target.getComponentRefs());
        snapshot.setAgentConfig(derivedAgentConfig);
        snapshot.setSmokeStatus("NOT_RUN");
        snapshot.setSmokeRunId(smokeRunId);
        snapshot.setPublishedAt(LocalDateTime.now());
        snapshot.setCreatedBy(operatorName());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);

        main.setContent(target.getContent());
        main.setAgentConfig(derivedAgentConfig);
        main.setStatus(1);
        main.setVersion(newVersion);
        main.setPublishedAt(LocalDateTime.now());
        main.setUpdatedBy(operatorName());
        main.setUpdatedAt(LocalDateTime.now());
        templateRepository.save(main);

        draftRepository.deleteByTemplateId(main.getId());
        rebuildRefs(main.getId(), snapshot.getId(), target.getContent());
        evictTemplateCache(templateCode);

        audit(main.getId(), templateCode, "ROLLBACK", main.getVersion(), target.getVersion(), newVersion,
                reason != null ? reason : "MANUAL", target.getContent());

        // B205：回滚新版本同样自动冒烟（事务提交后触发）
        triggerSmokeAfterCommit(templateCode, snapshot.getId(), smokeRunId);
        return new PublishResult(templateCode, newVersion, smokeRunId, LocalDateTime.now(),
                new GateResult(true, List.of()));
    }

    /** 手动"重新验证"入口（路由到 BuilderSmokeService；templateId 查主表） */
    public String resmoke(String templateCode, String version) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        if (builderSmokeService == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "冒烟服务未初始化");
        }
        return builderSmokeService.resmoke(main.getId(), version);
    }

    /**
     * 事务提交后触发异步冒烟（对齐 AgentPromptService triggerSmokeAfterCommit）。
     * 冒烟依赖生效后的版本行（含 component_refs），必须在事务提交后读取，
     * 否则异步线程可能读到未提交数据 → 冒烟永不落结果（NOT_RUN 悬挂）。
     */
    private void triggerSmokeAfterCommit(String templateCode, Long versionId, String smokeRunId) {
        if (builderSmokeService == null) return;
        try {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            builderSmokeService.smoke(templateCode, versionId, smokeRunId);
                        }
                    });
        } catch (IllegalStateException e) {
            // 无活动事务（如单测直调）→ 直接异步触发
            builderSmokeService.smoke(templateCode, versionId, smokeRunId);
        }
    }

    /** 下线 — status=2 + 失效缓存 */
    @Transactional
    public void offline(String templateCode) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        main.setStatus(2);
        main.setUpdatedBy(operatorName());
        main.setUpdatedAt(LocalDateTime.now());
        templateRepository.save(main);
        evictTemplateCache(templateCode);
        audit(main.getId(), templateCode, "OFFLINE", main.getVersion(), main.getVersion(), null, null, null);
    }

    // ============================================================
    //  查询（#7/#8/#9/#13/#15）
    // ============================================================

    public Page<AtbTemplate> list(String category, Integer status, Pageable pageable) {
        if (category != null && !category.isBlank() && status != null) {
            return templateRepository.findByCategoryAndStatus(category, status, pageable);
        }
        if (category != null && !category.isBlank()) {
            return templateRepository.findByCategory(category, pageable);
        }
        if (status != null) {
            return templateRepository.findByStatus(status, pageable);
        }
        return templateRepository.findAll(pageable);
    }

    public AtbTemplate detail(String templateCode) {
        return templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
    }

    /** 编辑器打开：读草稿（无草稿回退发布版） */
    public DraftOpenResult draft(String templateCode) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        Optional<AtbTemplateDraft> draft = draftRepository.findByTemplateId(main.getId());
        return new DraftOpenResult(
                draft.isPresent() ? draft.get().getContent() : main.getContent(),
                draft.isPresent() ? draft.get().getRevision() : 0,
                draft.isPresent() ? draft.get().getBaseVersion() : main.getVersion(),
                draft.isPresent());
    }

    public List<AtbTemplateVersion> versions(String templateCode) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        return versionRepository.findByTemplateIdOrderByIdDesc(main.getId());
    }

    /** #15 references — 引用清单（按模板 id，含组件/agent 明细，服务端事实） */
    public Map<String, Object> references(String templateCode) {
        AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
        List<AtbComponentRef> refs = refRepository.findByTemplateId(main.getId());
        List<String> componentCodes = refs.stream().map(AtbComponentRef::getComponentCode).distinct().toList();
        List<String> agentCodes = refs.stream().map(AtbComponentRef::getAgentCode)
                .filter(a -> a != null && !a.isBlank()).distinct().toList();
        return Map.of(
                "templateId", main.getId(),
                "templateCode", templateCode,
                "status", main.getStatus(),
                "version", main.getVersion(),
                "components", componentCodes,
                "agents", agentCodes);
    }

    // ============================================================
    //  #3 预览
    // ============================================================

    /**
     * 预览渲染 — 入参三选一互斥（API 设计拍板 #9）：
     * content（无状态，优先）/ templateCode + source=draft|published（已保存，draft 无草稿回退发布版）。
     *
     * @return html + components 明细 + elapsedMs
     */
    public BuilderRenderService.RenderResult preview(String content, String templateCode, String source,
                                                     Map<String, Object> previewData, boolean mockAgent) {
        String tree;
        if (content != null && !content.isBlank()) {
            tree = content;
        } else if (templateCode != null && !templateCode.isBlank()) {
            AtbTemplate main = templateRepository.findByTemplateCode(templateCode)
                    .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_TEMPLATE_NOT_FOUND, "模板不存在"));
            if ("published".equals(source)) {
                tree = main.getContent();
            } else {
                tree = draftRepository.findByTemplateId(main.getId())
                        .map(AtbTemplateDraft::getContent).orElse(main.getContent());
            }
        } else {
            throw new ApiException(ErrorCode.PARAM_INVALID, "预览入参互斥非法：content 与 templateCode 二选一");
        }
        if (tree == null || tree.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "模板内容为空");
        }
        Map<String, Object> data = previewData != null ? new LinkedHashMap<>(previewData) : new LinkedHashMap<>();
        // T5-2 数据实例装配：执行 data_source_config 的 REMOTE（score_rank/score_weight_result）→ 硬数据进 data
        if (atbDataAssembler != null) {
            atbDataAssembler.assemble(templateCode, data);
        }
        Map<String, Object> ai = mockAgent ? buildAgentMock(tree) : Map.of();
        return builderRenderService.render(tree, new RenderContext(data, ai));
    }

    // ============================================================
    //  内部工具
    // ============================================================

    /** 重建 ref（草稿行 version_id IS NULL；版本行 version_id=快照 id）—— 先删后插 */
    private void rebuildRefs(Long templateId, Long versionId, String content) {
        if (versionId == null) {
            refRepository.deleteByTemplateIdAndTemplateVersionIdIsNull(templateId);
        } else {
            refRepository.deleteByTemplateId(templateId);
        }
        List<ComponentRefDeriver.Ref> refs = componentRefDeriver.derive(content);
        for (ComponentRefDeriver.Ref r : refs) {
            AtbComponentRef ref = new AtbComponentRef();
            ref.setTemplateId(templateId);
            ref.setTemplateVersionId(versionId);
            ref.setNodeId(r.nodeId());
            ref.setComponentCode(r.componentCode());
            ref.setAgentCode(r.agentCode());
            refRepository.save(ref);
        }
    }

    /** component_refs 组件版本清单（快照审计）：{componentCode → definitionVersionId + version} */
    private String buildComponentRefs(String content) {
        List<ComponentRefDeriver.Ref> refs = componentRefDeriver.derive(content);
        List<Map<String, Object>> list = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (ComponentRefDeriver.Ref r : refs) {
            if (seen.put(r.componentCode(), true) != null) {
                continue;
            }
            Optional<AtbComponentDefinitionVersion> v = componentVersionRepository
                    .findFirstByComponentCodeOrderByIdDesc(r.componentCode());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("componentCode", r.componentCode());
            item.put("definitionVersionId", v.map(AtbComponentDefinitionVersion::getId).orElse(null));
            item.put("version", v.map(AtbComponentDefinitionVersion::getVersion).orElse(null));
            list.add(item);
        }
        try {
            return MAPPER.writeValueAsString(list);
        } catch (Exception e) {
            return "[]";
        }
    }

    /** 构建 agent mock 上下文（委托 AgentMockFactory；字段未注入时返回空防御） */
    Map<String, Object> buildAgentMock(String content) {
        return agentMockFactory != null ? agentMockFactory.build(content) : Map.of();
    }

    /** 构建 mock 渲染上下文（门禁 mock render 用：data 空 + agent mock） */
    private RenderContext buildMockContext(String content) {
        return new RenderContext(Map.of(), buildAgentMock(content));
    }

    private BuilderConflictException conflict(AtbTemplate main, AtbTemplateDraft draft, String msg) {
        return new BuilderConflictException(msg,
                draft != null ? draft.getRevision() : 0,
                main.getVersion(),
                draft != null ? draft.getUpdatedBy() : null,
                draft != null && draft.getUpdatedAt() != null
                        ? draft.getUpdatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        : null);
    }

    private void audit(Long templateId, String templateCode, String operation, String fromVersion,
                       String toVersion, String createdVersion, String reason, String newValue) {
        AtbTemplateChangeLog log = new AtbTemplateChangeLog();
        log.setTemplateId(templateId);
        log.setTemplateCode(templateCode);
        log.setOperation(operation);
        log.setFromVersion(fromVersion);
        log.setToVersion(toVersion);
        log.setCreatedVersion(createdVersion);
        log.setReason(reason);
        log.setNewValue(newValue);
        log.setOperatorId(AdminContext.getCurrentUserId());
        log.setOperatorName(operatorName());
        log.setChangedAt(LocalDateTime.now());
        changeLogRepository.save(log);
    }

    private void evictTemplateCache(String templateCode) {
        // 模板渲染缓存（B204 无显式缓存层；预留失效点，B205 冒烟/渲染接入时挂钩）
        log.debug("[AtbTemplate] 模板缓存失效点: {}", templateCode);
    }

    private String operatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    // ========== DTO ==========

    public record SaveResult(String templateCode, String baseVersion, int revision,
                             String derivedAgentConfig, AtbValidation validation) {}

    public record DraftOpenResult(String content, int revision, String baseVersion, boolean hasDraft) {}

    public record GateItem(String type, String result, String message) {}

    public record GateResult(boolean passed, List<GateItem> items) {}

    public record PublishResult(String templateCode, String version, String smokeRunId,
                                LocalDateTime publishedAt, GateResult gate) {}
}
