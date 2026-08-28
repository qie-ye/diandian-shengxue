package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.common.security.AdminContext;
import com.fkw.reportengine.atb.ComponentCompatibilityChecker;
import com.fkw.reportengine.atb.ComponentDefinitionReader;
import com.fkw.reportengine.atb.ComponentSchemaValidator;
import com.fkw.reportengine.atb.DbComponentDefinitionReader;
import com.fkw.reportengine.atb.VersionUtil;
import com.fkw.reportengine.atb.render.BuilderRenderService;
import com.fkw.reportengine.atb.render.RenderContext;
import com.fkw.reportengine.controller.BuilderConflictException;
import com.fkw.reportengine.entity.AtbComponentChangeLog;
import com.fkw.reportengine.entity.AtbComponentDefinition;
import com.fkw.reportengine.entity.AtbComponentDefinitionDraft;
import com.fkw.reportengine.entity.AtbComponentDefinitionVersion;
import com.fkw.reportengine.repository.AtbComponentChangeLogRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionDraftRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionVersionRepository;
import com.fkw.reportengine.repository.AtbComponentRefRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * ATB 组件定义服务 — 组件域状态机（数据库设计 §8.4）。
 *
 * <ul>
 *   <li>save：方言校验 + 模板安全扫描（硬错误拒存）；revision 乐观锁（陈旧 → 409 BuilderConflictException）；</li>
 *   <li>publish：双校验 409 → 门禁（兼容性检查 FAIL 拒发 + 影响半径 mock render 全组件非 FAIL）
 *       → 事务（版本快照 NOT_RUN → 主表更新 version 数值递增 → 清草稿 → 失效缓存 → 审计 PUBLISH）；</li>
 *   <li>rollback = 以历史内容发新版本（同一 publish 事务 + 兼容门禁）；offline = status=2 + 失效缓存。</li>
 * </ul>
 * <p>组件级冒烟 P2 启用（smoke 三件套预留，V1 恒 NOT_RUN）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComponentDefinitionService {

    private final AtbComponentDefinitionRepository definitionRepository;
    private final AtbComponentDefinitionVersionRepository versionRepository;
    private final AtbComponentDefinitionDraftRepository draftRepository;
    private final AtbComponentChangeLogRepository changeLogRepository;
    private final AtbComponentRefRepository refRepository;
    private final DbComponentDefinitionReader definitionReader;
    private final ComponentSchemaValidator schemaValidator = new ComponentSchemaValidator();
    private final ComponentCompatibilityChecker compatibilityChecker = new ComponentCompatibilityChecker();
    private final BuilderRenderService builderRenderService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // ============================================================
    //  新建组件（草稿）
    // ============================================================

    /**
     * 新建组件 — 生成草稿（status 主表不落，草稿表起），componentCode 唯一性校验。
     *
     * @param componentCode 组件编码（^[a-z][a-z0-9_]*$）
     * @param payload 完整定义 JSON
     * @return 草稿 revision（=1）
     */
    @Transactional
    public int create(String componentCode, String payload) {
        validateCodeAndPayload(componentCode, payload);
        if (definitionRepository.existsByComponentCode(componentCode)
                || draftRepository.findByComponentCode(componentCode).isPresent()) {
            throw new ApiException(ErrorCode.BUILDER_COMPONENT_CODE_EXISTS, "组件编码已存在: " + componentCode);
        }
        AtbComponentDefinitionDraft draft = new AtbComponentDefinitionDraft();
        draft.setComponentCode(componentCode);
        draft.setPayload(payload);
        draft.setBaseVersion("v0.0"); // 从未发布：主表无版本，草稿基于空版本
        draft.setRevision(1);
        draft.setUpdatedBy(operatorName());
        draft.setUpdatedAt(LocalDateTime.now());
        draftRepository.save(draft);
        audit(componentCode, "SAVE", null, null, null, null, payload);
        return 1;
    }

    /**
     * 保存组件草稿 — 方言校验（硬错误拒存）+ revision 乐观锁（陈旧 → 409）。
     *
     * @param componentCode 组件编码
     * @param payload 草稿完整定义 JSON
     * @param revision 乐观锁（首存 0 或当前草稿 revision；不匹配 → 409）
     * @return 新 revision
     */
    @Transactional
    public int save(String componentCode, String payload, Integer revision) {
        validateCodeAndPayload(componentCode, payload);
        AtbComponentDefinitionDraft draft = draftRepository.findByComponentCode(componentCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND,
                        "组件不存在或尚无草稿: " + componentCode + "（请先调用新建接口）"));

        int currentRev = draft.getRevision() == null ? 0 : draft.getRevision();
        int sentRev = revision == null ? -1 : revision;
        boolean firstSave = sentRev == 0; // 新建后首存传 0（对齐模板域语义）
        if (!firstSave && sentRev != currentRev) {
            throw conflict(componentCode, draft, "草稿已被他人更新，请基于最新版本重试");
        }
        draft.setPayload(payload);
        draft.setRevision(currentRev + 1);
        draft.setUpdatedBy(operatorName());
        draft.setUpdatedAt(LocalDateTime.now());
        draftRepository.save(draft);
        audit(componentCode, "SAVE", draft.getBaseVersion(), null, null, null, payload);
        return draft.getRevision();
    }

    // ============================================================
    //  发布（门禁）
    // ============================================================

    /**
     * 发布组件 — 双校验 409 + 兼容性门禁 + 影响半径 mock render，失败草稿完全不变。
     *
     * @param componentCode 组件编码
     * @param baseVersion 草稿基于的发布版本（≠ 主表当前版本 → 409）
     * @param revision 草稿 revision（≠ 草稿表值 → 409）
     * @return 发布结果（version）
     */
    @Transactional
    public PublishResult publish(String componentCode, String baseVersion, Integer revision) {
        AtbComponentDefinitionDraft draft = draftRepository.findByComponentCode(componentCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND, "组件不存在或尚无草稿"));
        AtbComponentDefinition main = definitionRepository.findByComponentCode(componentCode).orElse(null);
        String mainVersion = main != null ? main.getVersion() : "v0.0";

        // 双校验 409
        if (!mainVersion.equals(baseVersion)) {
            throw conflict(componentCode, draft, "草稿基于的发布版本已过期（当前 " + mainVersion + "）");
        }
        int sentRev = revision == null ? -1 : revision;
        if (sentRev != draft.getRevision()) {
            throw conflict(componentCode, draft, "草稿 revision 不匹配（当前 " + draft.getRevision() + "）");
        }

        // 门禁：兼容性检查（首次发布 main=null 跳过；变更则 FAIL 拒发）
        if (main != null) {
            ComponentCompatibilityChecker.Result comp = compatibilityChecker.check(main.getPayload(), draft.getPayload());
            if (!comp.compatible()) {
                // 门禁失败：草稿完全不变（revision 不增、不清、无新版本）
                audit(componentCode, "PUBLISH", mainVersion, null, null, "COMPAT_FAIL",
                        "破坏性变更拒发: " + comp.issues());
                throw new ApiException(ErrorCode.BUILDER_COMPONENT_INCOMPATIBLE,
                        "组件变更破坏兼容性，发布门禁拒绝（影响半径请先修复引用模板）: " + comp.issues());
            }
        }

        // 门禁：影响半径 mock render（引用该组件的模板渲染断言非 FAIL）
        List<Long> affectedTemplates = refRepository.findTemplateIdsByComponentCode(componentCode);
        List<String> renderFailures = mockRenderAffectedTemplates(affectedTemplates);
        if (!renderFailures.isEmpty()) {
            audit(componentCode, "PUBLISH", mainVersion, null, null, "GATE_FAIL",
                    "影响半径渲染失败: " + renderFailures);
            throw new ApiException(ErrorCode.BUILDER_GATEWAY_FAIL,
                    "组件发布门禁未通过（影响半径模板渲染失败）: " + renderFailures);
        }

        // 事务：版本快照 → 主表 → 清草稿 → 失效缓存 → 审计
        String newVersion = main != null ? VersionUtil.nextVersion(main.getVersion()) : "v1.0";
        AtbComponentDefinitionVersion versionSnapshot = new AtbComponentDefinitionVersion();
        versionSnapshot.setComponentCode(componentCode);
        versionSnapshot.setVersion(newVersion);
        versionSnapshot.setPayload(draft.getPayload());
        versionSnapshot.setSmokeStatus("NOT_RUN");
        versionSnapshot.setPublishedAt(LocalDateTime.now());
        versionSnapshot.setCreatedBy(operatorName());
        versionSnapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(versionSnapshot);

        AtbComponentDefinition def;
        if (main == null) {
            def = new AtbComponentDefinition();
            def.setComponentCode(componentCode);
            def.setCreatedBy(operatorName());
            def.setCreatedAt(LocalDateTime.now());
        } else {
            def = main;
        }
        fillFromPayload(def, draft.getPayload());
        def.setStatus(1);
        def.setVersion(newVersion);
        def.setPublishedAt(LocalDateTime.now());
        def.setUpdatedBy(operatorName());
        def.setUpdatedAt(LocalDateTime.now());
        definitionRepository.save(def);

        draftRepository.deleteByComponentCode(componentCode);
        definitionReader.evictComponent(componentCode);

        audit(componentCode, "PUBLISH", mainVersion, newVersion, newVersion, null, draft.getPayload());
        return new PublishResult(newVersion, versionSnapshot.getId(), affectedTemplates.size());
    }

    /** 影响半径 mock render：引用该组件的模板渲染断言全组件非 FAIL */
    private List<String> mockRenderAffectedTemplates(List<Long> templateIds) {
        if (templateIds == null || templateIds.isEmpty()) {
            return List.of();
        }
        List<String> failures = new java.util.ArrayList<>();
        for (Long templateId : templateIds) {
            String content = jdbcTemplate.query(
                    "SELECT content FROM t_atb_template WHERE id = ?", rs -> rs.next() ? rs.getString(1) : null, templateId);
            if (content == null || content.isBlank()) {
                continue;
            }
            BuilderRenderService.RenderResult r = builderRenderService.render(content, new RenderContext(Map.of(), Map.of()));
            r.components().stream()
                    .filter(c -> "FAIL".equals(c.status()))
                    .forEach(c -> failures.add("template#" + templateId + ":" + c.componentCode() + ":" + c.error()));
        }
        return failures;
    }

    // ============================================================
    //  回滚 / 下线
    // ============================================================

    /**
     * 回滚 — 以历史版本内容发新版本（同一 publish 事务 + 兼容门禁），审计 ROLLBACK。
     *
     * @param componentCode 组件编码
     * @param targetVersion 目标版本（版本表内存在）
     * @param reason ROLLBACK 原因（SMOKE_FAIL/MANUAL/COMPAT_FAIL）
     * @return 新版本号
     */
    @Transactional
    public PublishResult rollback(String componentCode, String targetVersion, String reason) {
        AtbComponentDefinitionVersion target = versionRepository
                .findByComponentCodeAndVersion(componentCode, targetVersion)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND,
                        "目标版本不存在: " + componentCode + "@" + targetVersion));
        AtbComponentDefinition main = definitionRepository.findByComponentCode(componentCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND, "组件不存在"));
        String newVersion = VersionUtil.nextVersion(main.getVersion());

        // 兼容门禁：回滚目标内容 vs 当前发布版（方向 = 以 target 发布，target 通常更旧，一般兼容）
        ComponentCompatibilityChecker.Result comp = compatibilityChecker.check(main.getPayload(), target.getPayload());
        if (!comp.compatible()) {
            audit(componentCode, "ROLLBACK", main.getVersion(), targetVersion, newVersion, "COMPAT_FAIL",
                    "回滚目标与当前发布版不兼容: " + comp.issues());
            throw new ApiException(ErrorCode.BUILDER_COMPONENT_INCOMPATIBLE,
                    "回滚目标与当前发布版不兼容: " + comp.issues());
        }

        AtbComponentDefinitionVersion snapshot = new AtbComponentDefinitionVersion();
        snapshot.setComponentCode(componentCode);
        snapshot.setVersion(newVersion);
        snapshot.setPayload(target.getPayload());
        snapshot.setSmokeStatus("NOT_RUN");
        snapshot.setPublishedAt(LocalDateTime.now());
        snapshot.setCreatedBy(operatorName());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);

        fillFromPayload(main, target.getPayload());
        main.setStatus(1);
        main.setVersion(newVersion);
        main.setPublishedAt(LocalDateTime.now());
        main.setUpdatedBy(operatorName());
        main.setUpdatedAt(LocalDateTime.now());
        definitionRepository.save(main);
        definitionReader.evictComponent(componentCode);

        audit(componentCode, "ROLLBACK", main.getVersion(), targetVersion, newVersion,
                reason != null ? reason : "MANUAL", target.getPayload());
        return new PublishResult(newVersion, snapshot.getId(), 0);
    }

    /** 下线 — status=2 + 失效缓存（组件不再进入编辑器组件栏） */
    @Transactional
    public void offline(String componentCode) {
        AtbComponentDefinition def = definitionRepository.findByComponentCode(componentCode)
                .orElseThrow(() -> new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND, "组件不存在"));
        def.setStatus(2);
        def.setUpdatedBy(operatorName());
        def.setUpdatedAt(LocalDateTime.now());
        definitionRepository.save(def);
        definitionReader.evictComponent(componentCode);
        audit(componentCode, "ROLLBACK", def.getVersion(), def.getVersion(), null, "MANUAL", null);
    }

    // ============================================================
    //  内部工具
    // ============================================================

    /** 从 payload 抽取索引列字段填充主表 */
    private void fillFromPayload(AtbComponentDefinition def, String payload) {
        try {
            JsonNode p = objectMapper.readTree(payload);
            def.setName(p.path("name").asText(def.getComponentCode()));
            def.setCategory(p.path("category").asText("basic"));
            def.setContainer(p.path("container").asBoolean(false) ? 1 : 0);
            def.setRendererKey(p.path("rendererKey").asText("freemarker"));
            def.setPayload(payload);
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BUILDER_COMPONENT_NOT_FOUND, "payload 解析失败");
        }
    }

    /** 编码 + payload 合法性校验（方言 + 模板安全扫描，硬错误拒存） */
    private void validateCodeAndPayload(String componentCode, String payload) {
        if (componentCode == null || !componentCode.matches("^[a-z][a-z0-9_]*$")) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "componentCode 非法（^[a-z][a-z0-9_]*$）");
        }
        try {
            JsonNode p = objectMapper.readTree(payload);
            if (!p.isObject()) {
                throw new ApiException(ErrorCode.BUILDER_BIND_INVALID, "payload 必须为对象");
            }
            // 方言校验：只校验 propsSchema/dataSchema/styleSchema 三个子 schema。
            // （不校验整个 payload——顶层 componentCode/name/template/rendererKey 等是组件属性，非 schema 关键字，
            //   传整个 payload 会误报 SCHEMA_KEYWORD_UNKNOWN）
            for (String f : new String[]{"propsSchema", "dataSchema", "styleSchema"}) {
                JsonNode sub = p.path(f);
                if (sub.isMissingNode() || sub.isNull()) {
                    continue; // 未声明该 schema = 合法
                }
                if (!sub.isObject()) {
                    throw new ApiException(ErrorCode.BUILDER_BIND_INVALID, f + " 必须为对象");
                }
                com.fkw.reportengine.atb.AtbValidation schemaValidation = schemaValidator.validate(sub.toString(), f);
                if (schemaValidation.hasHard()) {
                    throw new ApiException(ErrorCode.BUILDER_BIND_INVALID, f + " 方言校验失败: " + schemaValidation.hard());
                }
            }
            // rendererKey=freemarker 时片段必填 + 安全扫描
            String rendererKey = p.path("rendererKey").asText("freemarker");
            if ("freemarker".equals(rendererKey)) {
                com.fkw.reportengine.atb.AtbValidation.Issue templateIssue =
                        schemaValidator.validateTemplate(p.path("template").asText(null));
                if (templateIssue != null) {
                    throw new ApiException(ErrorCode.BUILDER_BIND_INVALID, "组件片段校验失败: " + templateIssue.message());
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(ErrorCode.BUILDER_BIND_INVALID, "payload 解析失败: " + e.getMessage());
        }
    }

    private BuilderConflictException conflict(String componentCode, AtbComponentDefinitionDraft draft, String msg) {
        return new BuilderConflictException(msg,
                draft.getRevision(),
                definitionRepository.findByComponentCode(componentCode).map(AtbComponentDefinition::getVersion).orElse("v0.0"),
                draft.getUpdatedBy(), draft.getUpdatedAt() != null ? draft.getUpdatedAt()
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
    }

    private void audit(String componentCode, String operation, String fromVersion, String toVersion,
                       String createdVersion, String reason, String newValue) {
        AtbComponentChangeLog log = new AtbComponentChangeLog();
        log.setComponentCode(componentCode);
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

    private String operatorName() {
        String name = AdminContext.getCurrentUsername();
        return name != null ? name : "SYSTEM";
    }

    /** 发布/回滚结果 */
    public record PublishResult(String version, Long versionId, int affectedTemplates) {}
}
