package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.common.TemplateNotFoundException;
import com.fkw.reportengine.audit.TemplateChangeAuditService;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.datasource.SqlSecurityValidator;
import com.fkw.reportengine.entity.AtbTemplate;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateChangeLog;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.entity.TemplateVersion;
import com.fkw.reportengine.appscope.agent.AgentConfig;
import com.fkw.reportengine.appscope.agent.AgentRegistry;
import com.fkw.reportengine.appscope.agent.AgentSpec;
import com.fkw.reportengine.gray.GrayWhiteListService;
import com.fkw.reportengine.repository.AtbTemplateRepository;
import com.fkw.reportengine.repository.SectionRepository;
import com.fkw.reportengine.repository.TemplateRepository;
import com.fkw.reportengine.repository.TemplateVersionRepository;
import com.fkw.reportengine.variable.VariableContractService;
import com.fkw.reportengine.variable.VariableContractValidator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 模板管理服务
 * 
 * 核心功能:
 * - 模板CRUD（含章节管理）
 * - 三级缓存（L1 Caffeine / L2 Redis / L3 MySQL）
 * - 灰度发布（version_gray_percent + agent_gray_percent）
 * - SQL安全校验（保存时自动触发）
 * 
 * 开发缓存: dev profile设置 spring.freemarker.cache=false
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateService {

    private final TemplateRepository templateRepository;
    private final SectionRepository sectionRepository;
    private final SqlSecurityValidator sqlSecurityValidator;
    private final ReportProperties reportProperties;
    private final VariableContractService variableContractService;
    /** 支持 LocalDateTime 序列化（Redis L2 缓存用），需显式注册 jsr310 模块 */
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final GrayWhiteListService grayWhiteListService;
    private final TemplateChangeAuditService templateChangeAuditService;
    /** Agent 注册表（agent_config 保存时校验 agentCode 可识别） */
    private final AgentRegistry agentRegistry;

    /** Redis模板（可选，未配置时仅使用L1缓存） */
    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    /** 版本快照仓库（可选，未配置时跳过快照功能） */
    @Autowired(required = false)
    private TemplateVersionRepository versionRepository;

    /** ATB 模板仓库（T3-1 跨表解析：findByCode 旧域查不到时回退 t_atb_template；字段注入避免构造器签名破坏） */
    @Autowired(required = false)
    private AtbTemplateRepository atbTemplateRepository;

    /** JdbcTemplate（T3-1 读 ATB data_source_config 列；字段注入避免构造器签名破坏） */
    @Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** L1缓存: Caffeine本地缓存（100条, TTL可配置） */
    private Cache<String, ReportTemplate> localCache;

    /** L2互斥锁Redis Key前缀 */
    private static final String LOCK_PREFIX = "lock:template:";
    /** L2缓存Redis Key前缀 */
    private static final String REDIS_PREFIX = "template:cache:";

    /**
     * 初始化L1本地缓存（Caffeine）
     */
    @PostConstruct
    public void init() {
        int l1Ttl = reportProperties.getCache().getL1TtlMinutes();
        this.localCache = Caffeine.newBuilder()
            .maximumSize(100)
            .expireAfterWrite(Duration.ofMinutes(l1Ttl))
            .recordStats()
            .build();
        log.info("[TemplateService] L1 Caffeine缓存初始化, TTL={}分钟", l1Ttl);
    }

    // ========== 查询 ==========

    /**
     * 按ID查询模板（带三级缓存 + 互斥锁防击穿）
     */
    public ReportTemplate findById(Long id) {
        return loadWithCache("template:id:" + id,
                () -> templateRepository.findById(id)
                        .orElseThrow(() -> new TemplateNotFoundException(id)));
    }

    /**
     * 按模板编码查询（带三级缓存）
     * <p>T3-1 跨表解析：<b>ATB 优先</b>——BINARY 精确查 t_atb_template（不走缓存，避免旧域大小写不敏感
     * 误命中 shengxue_G1 且被 Redis L2 缓存固化）；未命中 ATB → 旧域 t_report_template（走缓存）。
     * ATB 返回 category=ATB 适配模板。
     */
    public ReportTemplate findByCode(String templateCode) {
        // ATB 检查放缓存之前：BINARY 精确 + 即时生效（不缓存），避免旧域误命中被缓存固化
        java.util.Optional<ReportTemplate> atb = findAtbAdapter(templateCode);
        if (atb.isPresent()) {
            return atb.get();
        }
        return loadWithCache("template:code:" + templateCode,
                () -> templateRepository.findByTemplateCode(templateCode)
                        .orElseThrow(() -> new TemplateNotFoundException(templateCode)));
    }

    /**
     * T3-1：BINARY 精确查 t_atb_template → 构造 ATB 适配 ReportTemplate。
     * <p>htmlContent=null（ATB 渲染走 BuilderRenderService）；agentConfig/dataSourceConfig 取自 ATB 主表；
     * category=ATB 作为分支标记（renderHtml/executeDataSources 据此走 ATB 链路）。
     */
    private java.util.Optional<ReportTemplate> findAtbAdapter(String templateCode) {
        if (jdbcTemplate == null) {
            return java.util.Optional.empty();
        }
        List<java.util.Map<String, Object>> rows;
        try {
            // BINARY 精确比较：避免大小写不敏感 collation 把 shengxue_g1(ATB) 与 shengxue_G1(旧域) 混判
            rows = jdbcTemplate.queryForList(
                    "SELECT id, template_code, template_name, agent_config, data_source_config, status "
                    + "FROM t_atb_template WHERE BINARY template_code = ?", templateCode);
        } catch (Exception e) {
            log.debug("[TemplateService] ATB 模板查询失败(非致命): code={}, error={}", templateCode, e.getMessage());
            return java.util.Optional.empty();
        }
        if (rows.isEmpty()) {
            return java.util.Optional.empty();
        }
        java.util.Map<String, Object> row = rows.get(0);
        ReportTemplate t = new ReportTemplate();
        t.setId(((Number) row.get("id")).longValue());
        t.setTemplateCode((String) row.get("template_code"));
        t.setTemplateName((String) row.get("template_name"));
        t.setCategory("ATB");
        t.setAgentConfig((String) row.get("agent_config"));
        t.setDataSourceConfig((String) row.get("data_source_config"));
        t.setStatus(row.get("status") == null ? null : ((Number) row.get("status")).intValue());
        // T3：ATB 模板 AI 编排全量命中（agentGray=100）——ATB 组件绑定 agent（xqzd_d1_report/角色），
        // 必须走编排产出 ai，否则业务组件无数据降级（isAgentEnabled = agentGrayPercent > 0）
        t.setAgentGrayPercent(100);
        return java.util.Optional.of(t);
    }

    /**
     * 加载模板的 Agent 编排配置（agent_config JSON 列 → AgentConfig）。
     * 无 agent_config / 解析失败返回 null（桥接走旧逻辑，不阻断）。
     */
    public com.fkw.reportengine.appscope.agent.AgentConfig loadAgentConfig(String templateCode) {
        try {
            ReportTemplate t = findByCode(templateCode);
            if (t == null || t.getAgentConfig() == null || t.getAgentConfig().isBlank()) {
                return null;
            }
            return com.fkw.reportengine.appscope.agent.AgentConfig.fromJson(t.getAgentConfig());
        } catch (Exception e) {
            log.warn("[TemplateService] 加载 agent_config 失败(降级返回 null): templateCode={}, error={}",
                    templateCode, e.getMessage());
            return null;
        }
    }

    /**
     * 三级缓存加载: L1 Caffeine → L2 Redis(带互斥锁) → L3 MySQL
     * 提取 findById/findByCode 的公共逻辑，消除重复嵌套。
     */
    private ReportTemplate loadWithCache(String cacheKey, Supplier<ReportTemplate> dbLoader) {
        ReportTemplate cached = localCache.getIfPresent(cacheKey);
        if (cached != null) return cached;

        if (redisTemplate == null) {
            return loadFromDbAndCache(cacheKey, dbLoader);
        }

        ReportTemplate fromRedis = getFromRedis(cacheKey);
        if (fromRedis != null) {
            localCache.put(cacheKey, fromRedis);
            return fromRedis;
        }

        return loadWithLock(cacheKey, dbLoader);
    }

    private ReportTemplate loadWithLock(String cacheKey, Supplier<ReportTemplate> dbLoader) {
        String lockKey = LOCK_PREFIX + cacheKey;
        boolean locked = acquireLock(lockKey);
        try {
            ReportTemplate doubleCheck = getFromRedis(cacheKey);
            if (doubleCheck != null) {
                localCache.put(cacheKey, doubleCheck);
                return doubleCheck;
            }
            return loadFromDbAndCache(cacheKey, dbLoader);
        } finally {
            if (locked) {
                releaseLock(lockKey);
            }
        }
    }

    private ReportTemplate loadFromDbAndCache(String cacheKey, Supplier<ReportTemplate> dbLoader) {
        ReportTemplate template = dbLoader.get();
        if (redisTemplate != null) {
            putToRedis(cacheKey, template);
        }
        localCache.put(cacheKey, template);
        return template;
    }

    /**
     * 分页查询模板列表
     */
    public Page<ReportTemplate> listTemplates(String category, Integer status, Pageable pageable) {
        boolean hasCategory = StringUtils.hasText(category);
        boolean hasStatus = status != null;

        if (hasCategory && hasStatus) return templateRepository.findByCategoryAndStatus(category, status, pageable);
        if (hasCategory) return templateRepository.findByCategory(category, pageable);
        if (hasStatus) return templateRepository.findByStatus(status, pageable);
        return templateRepository.findAll(pageable);
    }

    /**
     * 查询模板的所有章节
     */
    public List<TemplateSection> findSections(Long templateId) {
        return sectionRepository.findByTemplateId(templateId);
    }

    // ========== 保存/更新 ==========

    /**
     * 保存模板（含安全校验 + 变量契约校验）
     *
     * 保存时自动触发:
     * 1. SQL安全校验（SQL_LOCAL类型）
     * 2. 变量契约提取与校验（AST分析）
     * 3. 变量完整性/类型兼容性/必填项覆盖检查
     *
     * 如果变量校验发现ERROR且配置为强制校验，则阻止保存
     */
    @Transactional
    public ReportTemplate saveTemplate(ReportTemplate template) {
        // 无 id 时若 code 已存在，自动绑定现有记录走更新（编辑器"保存已有模板"语义）
        boolean isUpdate = template.getId() != null;
        if (!isUpdate) {
            java.util.Optional<ReportTemplate> existing =
                templateRepository.findByTemplateCode(template.getTemplateCode());
            if (existing.isPresent()) {
                template.setId(existing.get().getId());
                isUpdate = true;
            }
        }

        // 更新时捕获旧模板快照（在合并 status/version 之前），供审计对比。
        // 注意: findById 返回 Hibernate 托管实体，save() 的 merge 会原地改写该实体，
        // 所以必须把旧值拷贝成脱离托管的快照，否则审计比较时 old==new 永远无差异。
        ReportTemplate oldForAudit = null;
        if (isUpdate) {
            ReportTemplate loaded = templateRepository.findById(template.getId()).orElse(null);
            if (loaded != null) {
                oldForAudit = snapshotForAudit(loaded);
            }
        }

        // 更新已有模板时保留发布/灰度状态：普通保存（编辑器"保存"）不应把已发布(2)/灰度(1)模板打回草稿(0)。
        // 状态变更只应通过 publish/rollback/offline 完成。
        if (isUpdate && oldForAudit != null) {
            if (oldForAudit.getStatus() != null) {
                template.setStatus(oldForAudit.getStatus());
            }
            // 版本号由发布时控制，普通保存不覆盖（避免把 v1.3 重置回默认 v1.0）
            if (template.getVersion() == null || template.getVersion().isBlank()
                    || "v1.0".equals(template.getVersion())) {
                template.setVersion(oldForAudit.getVersion());
            }
        }

        validateDataSourceConfig(template.getDataSourceConfig());
        validateNoHtmlEntityPollution(template);

        VariableContractValidator.ValidationReport varReport =
            variableContractService.validateOnSave(template);

        if (varReport.hasErrors() && reportProperties.isVariableValidationEnforced()) {
            log.error("[TemplateService] 模板变量校验未通过，阻止保存: code={}, errors={}",
                template.getTemplateCode(), varReport.getErrorCount());
            throw new ApiException(ErrorCode.TEMPLATE_VARIABLE_INVALID,
                "变量校验失败: " + varReport.getMessage());
        }

        if (template.getId() != null) {
            snapshotPreviousVersion(template.getId());
        }

        ReportTemplate saved = templateRepository.save(template);

        // 异步记录模板改动审计
        templateChangeAuditService.auditSave(oldForAudit, saved);

        evictCache(saved.getTemplateCode());
        evictById(saved.getId());

        log.info("[TemplateService] 模板保存成功: code={}, id={}, status={}, varStatus={}",
            saved.getTemplateCode(), saved.getId(), saved.getStatus(), varReport.getStatus());
        return saved;
    }

    /**
     * 仅更新模板的 Agent 编排配置（agent_config），不触碰 htmlContent/status/version 等其他字段。
     *
     * <p>编辑器 Vue 壳侧边栏「Agent编排」面板调用：旧 iframe 编辑器（static/editor）保存 payload
     * 不含 agent_config（editor-main.js doSave），若走 saveTemplate 会把已编排的 agent 清空；
     * 本接口只更新编排列，避免误清画布内容。
     *
     * <p>保存前校验 agent_config 为合法编排 JSON，且每个 agentCode 都能被
     * {@link AgentRegistry#required(String)} 识别（含 DB 新建智能体，动态热加载），
     * 未知 agentCode 直接拒绝，避免生成时才暴露。
     *
     * @param templateId  模板 id
     * @param agentConfig agent_config JSON（可含新建智能体）
     * @return 更新后的模板
     */
    @Transactional
    public ReportTemplate updateAgentConfig(Long templateId, String agentConfig) {
        if (templateId == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "模板 id 不能为空");
        }
        ReportTemplate loaded = templateRepository.findById(templateId)
                .orElseThrow(() -> new TemplateNotFoundException(templateId));

        // 容错：空串/纯空白视为清空编排
        String normalized = (agentConfig == null || agentConfig.isBlank())
                ? null : agentConfig.trim();

        if (normalized != null) {
            AgentConfig parsed = AgentConfig.fromJson(normalized);
            if (parsed == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "agent_config 不是合法的 Agent 编排 JSON");
            }
            // 逐个 agentCode 校验可识别（DB 新建智能体经 required() 动态热加载后命中）
            for (AgentSpec spec : parsed.getAgents()) {
                try {
                    agentRegistry.required(spec.getAgentCode());
                } catch (IllegalStateException e) {
                    throw new ApiException(ErrorCode.PARAM_INVALID,
                            "智能体未被识别: " + spec.getAgentCode() + "（请先在提示词管理新建该智能体）");
                }
            }
        }

        ReportTemplate oldForAudit = snapshotForAudit(loaded);
        loaded.setAgentConfig(normalized);
        loaded.setUpdatedAt(java.time.LocalDateTime.now());
        ReportTemplate saved = templateRepository.save(loaded);

        templateChangeAuditService.auditSave(oldForAudit, saved);

        evictCache(saved.getTemplateCode());
        evictById(saved.getId());

        log.info("[TemplateService] 更新 agent_config: code={}, id={}, agents={}",
            saved.getTemplateCode(), saved.getId(),
            normalized != null ? AgentConfig.fromJson(normalized).getAgents().size() : 0);
        return saved;
    }

    /**
     * 保存模板修改前的版本快照（用于版本回滚）
     */
    private void snapshotPreviousVersion(Long templateId) {
        if (versionRepository == null) return;
        templateRepository.findById(templateId).ifPresent(old -> {
            TemplateVersion snap = new TemplateVersion();
            snap.setTemplateId(old.getId());
            snap.setTemplateCode(old.getTemplateCode());
            snap.setTemplateName(old.getTemplateName());
            snap.setCategory(old.getCategory());
            snap.setHtmlContent(old.getHtmlContent());
            snap.setCssContent(old.getCssContent());
            snap.setDataSourceConfig(old.getDataSourceConfig());
            snap.setVersion(old.getVersion());
            snap.setStatus(old.getStatus());
            snap.setSnapshotAt(java.time.LocalDateTime.now());
            versionRepository.save(snap);
            log.info("[TemplateService] 版本快照已保存: code={}, version={}",
                old.getTemplateCode(), old.getVersion());
        });
    }

    /**
     * 获取模板的版本快照历史
     */
    public List<TemplateVersion> getVersionHistory(Long templateId) {
        if (versionRepository == null) return List.of();
        return versionRepository.findByTemplateIdOrderBySnapshotAtDesc(templateId);
    }

    /**
     * 复制模板为草稿（阶段 B1：复制模板换 agent）。
     *
     * <p>复制源模板的 html/css/data_source/variables/preview，替换 agent_config 为新编排
     * （运营可自由勾选挂配，含新建智能体），新模板 status=0（草稿）。
     *
     * @param sourceTemplateId 源模板 id
     * @param newTemplateCode  新模板 code（唯一）
     * @param newTemplateName  新模板名称
     * @param newAgentConfig   新 agent_config JSON（可为 null = 继承源）
     * @return 新模板
     */
    @Transactional
    public ReportTemplate copyTemplate(Long sourceTemplateId, String newTemplateCode,
                                       String newTemplateName, String newAgentConfig) {
        if (newTemplateCode == null || newTemplateCode.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "新模板 code 不能为空");
        }
        if (templateRepository.findByTemplateCode(newTemplateCode).isPresent()) {
            throw new ApiException(ErrorCode.TEMPLATE_CODE_EXISTS, "模板 code 已存在: " + newTemplateCode);
        }
        ReportTemplate src = findById(sourceTemplateId);

        ReportTemplate copy = new ReportTemplate();
        copy.setTemplateCode(newTemplateCode);
        copy.setTemplateName(newTemplateName != null ? newTemplateName : src.getTemplateName() + "（副本）");
        copy.setCategory(src.getCategory());
        copy.setHtmlContent(src.getHtmlContent());
        copy.setCssContent(src.getCssContent());
        copy.setVariablesContract(src.getVariablesContract());
        copy.setPreviewData(src.getPreviewData());
        copy.setDataSourceConfig(src.getDataSourceConfig());
        copy.setAiSchema(src.getAiSchema());
        copy.setFactCheckConfig(src.getFactCheckConfig());
        copy.setFallbackConfig(src.getFallbackConfig());
        copy.setCorrectionModel(src.getCorrectionModel());
        copy.setThemeId(src.getThemeId());
        // agent_config：允许替换编排（新 agent 组合）
        copy.setAgentConfig(newAgentConfig != null && !newAgentConfig.isBlank()
                ? newAgentConfig : src.getAgentConfig());
        copy.setVersion("v1.0");
        copy.setStatus(0); // 草稿
        copy.setVersionGrayPercent(0);
        copy.setAgentGrayPercent(0);
        copy.setCreatedAt(java.time.LocalDateTime.now());
        copy.setUpdatedAt(java.time.LocalDateTime.now());

        ReportTemplate saved = templateRepository.save(copy);
        log.info("[TemplateService] 复制模板: {} -> {} (status=DRAFT)", src.getTemplateCode(), newTemplateCode);
        return saved;
    }

    @Transactional
    public ReportTemplate restoreVersion(Long versionId) {
        if (versionRepository == null) throw new ApiException(ErrorCode.TEMPLATE_NOT_FOUND,
            "版本历史功能未启用");
        TemplateVersion snap = versionRepository.findById(versionId)
            .orElseThrow(() -> new ApiException(ErrorCode.TEMPLATE_NOT_FOUND,
                "版本快照不存在: " + versionId));

        ReportTemplate template = findByCode(snap.getTemplateCode());
        template.setHtmlContent(snap.getHtmlContent());
        template.setCssContent(snap.getCssContent());
        template.setDataSourceConfig(snap.getDataSourceConfig());
        template.setVersion(snap.getVersion());
        template.setTemplateName(snap.getTemplateName());

        return saveTemplate(template);
    }

    /**
     * 保存模板章节
     */
    @Transactional
    public void saveSections(Long templateId, List<TemplateSection> sections) {
        if (sections == null || sections.isEmpty()) {
            log.warn("[TemplateService] 章节列表为空, 删除所有章节: templateId={}", templateId);
            sectionRepository.deleteByTemplateId(templateId);
            return;
        }
        sectionRepository.deleteByTemplateId(templateId);
        
        // 保存新章节
        for (TemplateSection section : sections) {
            section.setTemplateId(templateId);
            sectionRepository.save(section);
        }
        
        log.info("[TemplateService] 章节保存成功: templateId={}, count={}", templateId, sections.size());
    }

    // ========== 发布/灰度 ==========

    /**
     * 发布模板（支持灰度）
     * 
     * @param templateId 模板ID
     * @param versionGrayPercent 模板版本灰度比例(0-100)
     * @param agentGrayPercent Agent模式灰度比例(0-100)
     */
    @Transactional
    public void publishTemplate(Long templateId, Integer versionGrayPercent, Integer agentGrayPercent) {
        ReportTemplate template = findById(templateId);
        
        if (!template.isDraft() && !template.isGray() && !template.isPublished()) {
            throw new ApiException(ErrorCode.TEMPLATE_STATUS_INVALID, "只有草稿、灰度或已发布状态的模板可以发布");
        }
        
        versionGrayPercent = clampPercent(versionGrayPercent);
        agentGrayPercent = clampPercent(agentGrayPercent);
        
        int newStatus = versionGrayPercent < 100 ? 1 : 2;
        
        templateRepository.updateStatus(templateId, newStatus);
        templateRepository.updateGrayPercent(templateId, versionGrayPercent, agentGrayPercent);

        templateChangeAuditService.auditOperation(template, TemplateChangeLog.OP_PUBLISH,
            "status=" + newStatus + ", versionGray=" + versionGrayPercent + ", agentGray=" + agentGrayPercent);

        evictCache(template.getTemplateCode());
        evictById(templateId);

        log.info("[TemplateService] 模板发布: id={}, status={}, versionGray={}, agentGray={}",
            templateId, newStatus, versionGrayPercent, agentGrayPercent);
    }

    /**
     * 一键回滚
     */
    @Transactional
    public void rollbackTemplate(Long templateId) {
        ReportTemplate template = findById(templateId);
        
        templateRepository.updateGrayPercent(templateId, 0, 0);
        templateRepository.updateStatus(templateId, 2); // 回到已发布状态

        templateChangeAuditService.auditOperation(template, TemplateChangeLog.OP_ROLLBACK, "灰度比例归零，回到已发布");

        evictCache(template.getTemplateCode());
        evictById(templateId);

        log.info("[TemplateService] 模板回滚: id={}", templateId);
    }

    /**
     * 下线模板
     */
    @Transactional
    public void offlineTemplate(Long templateId) {
        ReportTemplate template = findById(templateId);
        templateRepository.updateStatus(templateId, 3); // 已下线

        templateChangeAuditService.auditOperation(template, TemplateChangeLog.OP_OFFLINE, null);

        evictCache(template.getTemplateCode());
        evictById(templateId);
        log.info("[TemplateService] 模板下线: id={}", templateId);
    }

    /**
     * 取消发布 —— 已发布/灰度/下线模板回到草稿(0)，可继续编辑或删除。
     */
    @Transactional
    public void unpublishTemplate(Long templateId) {
        ReportTemplate template = findById(templateId);
        templateRepository.updateGrayPercent(templateId, 0, 0);
        templateRepository.updateStatus(templateId, 0); // 草稿

        templateChangeAuditService.auditOperation(template, TemplateChangeLog.OP_UNPUBLISH, "灰度比例归零，回到草稿");

        evictCache(template.getTemplateCode());
        evictById(templateId);
        log.info("[TemplateService] 模板取消发布: id={}, code={}", templateId, template.getTemplateCode());
    }

    @Transactional
    public void deleteTemplate(Long templateId) {
        // 删除前取模板信息用于审计 + 清缓存
        ReportTemplate template = templateRepository.findById(templateId).orElse(null);
        if (template != null) {
            evictCache(template.getTemplateCode());
            templateChangeAuditService.auditOperation(template, TemplateChangeLog.OP_DELETE, null);
        }
        sectionRepository.deleteByTemplateId(templateId);
        templateRepository.deleteById(templateId);
        evictById(templateId);
        log.info("[TemplateService] 模板删除: id={}", templateId);
    }

    // ========== 灰度路由 ==========

    /**
     * 判断用户是否命中Agent灰度
     * 规则: 白名单 > 百分比; hash(userId + templateCode + "AGENT") % 100 < agentGrayPercent
     */
    public boolean shouldUseAgent(Long userId, ReportTemplate template) {
        if (!template.isAgentEnabled()) return false;
        if (grayWhiteListService.isWhiteListed(template.getTemplateCode(), userId, "AGENT")) return true;

        Integer grayPercent = template.getAgentGrayPercent();
        if (grayPercent == null || grayPercent <= 0) return false;
        if (grayPercent >= 100) return true;

        int hash = Math.abs((userId + template.getTemplateCode() + "AGENT").hashCode()) % 100;
        return hash < grayPercent;
    }

    /**
     * 判断用户是否命中版本灰度
     * 规则: 白名单 > 百分比; hash(userId + templateCode + "VERSION") % 100 < versionGrayPercent
     */
    public boolean shouldUseNewVersion(Long userId, ReportTemplate template) {
        if (grayWhiteListService.isWhiteListed(template.getTemplateCode(), userId, "VERSION")) return true;

        Integer grayPercent = template.getVersionGrayPercent();
        if (grayPercent == null || grayPercent <= 0) return false;
        if (grayPercent >= 100) return true;

        int hash = Math.abs((userId + template.getTemplateCode() + "VERSION").hashCode()) % 100;
        return hash < grayPercent;
    }

    // ========== 缓存管理 ==========

    /**
     * 清除模板缓存（L1 + L2）
     */
    public void evictCache(String templateCode) {
        // 清除L1
        localCache.invalidate("template:code:" + templateCode);
        localCache.invalidate("template:id:" + templateCode); // 尽量清除

        // 清除L2
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(REDIS_PREFIX + "template:code:" + templateCode);
                // 通过ID的缓存需要scan清除（简化：直接根据模板代码清除对应的key）
            } catch (Exception e) {
                log.warn("[TemplateService] Redis缓存清除失败: {}", e.getMessage());
            }
        }

        log.debug("[TemplateService] 缓存清除: {}", templateCode);
    }

    /**
     * 清除模板缓存（按ID维度，L1 + L2）。
     * findById 使用 template:id:{id} 作为缓存 key，必须单独清除，
     * 否则保存后 findById 仍命中旧缓存。
     */
    public void evictById(Long templateId) {
        if (templateId == null) return;
        // 清除L1
        localCache.invalidate("template:id:" + templateId);
        // 清除L2
        if (redisTemplate != null) {
            try {
                redisTemplate.delete(REDIS_PREFIX + "template:id:" + templateId);
            } catch (Exception e) {
                log.warn("[TemplateService] Redis缓存清除失败(id): {}", e.getMessage());
            }
        }
        log.debug("[TemplateService] 缓存清除(id): {}", templateId);
    }

    // ========== L2 Redis缓存私有方法 ==========

    /**
     * 从Redis获取模板（反序列化）
     */
    private ReportTemplate getFromRedis(String cacheKey) {
        try {
            String json = redisTemplate.opsForValue().get(REDIS_PREFIX + cacheKey);
            if (json != null) {
                log.debug("[TemplateService] L2缓存命中: {}", cacheKey);
                return objectMapper.readValue(json, ReportTemplate.class);
            }
        } catch (Exception e) {
            log.warn("[TemplateService] Redis反序列化失败: key={}, error={}", cacheKey, e.getMessage());
        }
        return null;
    }

    /**
     * 写入Redis缓存（序列化）
     */
    private void putToRedis(String cacheKey, ReportTemplate template) {
        try {
            String json = objectMapper.writeValueAsString(template);
            int l2Ttl = reportProperties.getCache().getL2TtlMinutes();
            redisTemplate.opsForValue().set(REDIS_PREFIX + cacheKey, json,
                Duration.ofMinutes(l2Ttl));
            log.debug("[TemplateService] L2缓存回填: {}, TTL={}分钟", cacheKey, l2Ttl);
        } catch (JsonProcessingException e) {
            log.warn("[TemplateService] Redis序列化失败: key={}, error={}", cacheKey, e.getMessage());
        }
    }

    /**
     * 获取互斥锁（SET NX EX）
     */
    private boolean acquireLock(String lockKey) {
        try {
            Boolean success = redisTemplate.opsForValue()
                .setIfAbsent(lockKey, "1",
                    Duration.ofSeconds(reportProperties.getCache().getLockTtlSeconds()));
            return Boolean.TRUE.equals(success);
        } catch (Exception e) {
            log.warn("[TemplateService] 获取锁失败: {}, error={}", lockKey, e.getMessage());
            return true; // 降级：允许执行
        }
    }

    /**
     * 释放互斥锁
     */
    private void releaseLock(String lockKey) {
        try {
            redisTemplate.delete(lockKey);
        } catch (Exception e) {
            log.warn("[TemplateService] 释放锁失败: {}, error={}", lockKey, e.getMessage());
        }
    }

    /**
     * 静默sleep
     */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 预热模板缓存
     */
    public void preheatCache(String templateCode) {
        try {
            templateRepository.findByTemplateCode(templateCode).ifPresent(template ->
                localCache.put("template:code:" + templateCode, template)
            );
        } catch (Exception e) {
            log.warn("[TemplateService] 缓存预热失败: {}", templateCode);
        }
    }

    // ========== 私有方法 ==========

    /**
     * 校验数据源配置中的SQL安全
     */
    private void validateDataSourceConfig(String dataSourceConfig) {
        if (dataSourceConfig == null || dataSourceConfig.isEmpty()) return;
        
        try {
            @SuppressWarnings("unchecked")
            java.util.List<Map<String, Object>> configs = objectMapper.readValue(dataSourceConfig, java.util.List.class);
            for (Map<String, Object> config : configs) {
                String type = (String) config.get("type");
                if ("SQL_LOCAL".equals(type)) {
                    String sql = (String) config.get("sql");
                    if (sql != null && !sql.isEmpty()) {
                        sqlSecurityValidator.validate(sql);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[TemplateService] 数据源配置校验失败, 阻止保存: {}", e.getMessage());
            throw new ApiException(ErrorCode.TEMPLATE_VARIABLE_INVALID,
                "数据源配置校验失败: " + e.getMessage());
        }
    }

    /**
     * 保存前校验模板 HTML 未被实体污染。
     * GrapesJS 对 FreeMarker 语法做 HTML 实体转义的典型信号：
     *   && -> &amp;&amp;  （FreeMarker 逻辑与）
     *   <# -> &lt;#    （FreeMarker 指令标签）
     * 出现即说明编辑器保护层失效，保存后模板必然损坏，直接阻断。
     */
    private void validateNoHtmlEntityPollution(ReportTemplate template) {
        String html = template.getHtmlContent();
        if (html == null || html.isEmpty()) return;
        if (html.contains("&amp;&amp;") || html.contains("&lt;#") || html.contains("&lt;/#")) {
            log.error("[TemplateService] 检测到模板 HTML 实体污染, 阻止保存: code={}", template.getTemplateCode());
            throw new ApiException(ErrorCode.TEMPLATE_VARIABLE_INVALID,
                "模板疑似被 HTML 实体污染（检测到 &amp;&amp; 或 &lt;#），请检查编辑器保护层后重试");
        }
    }

    private int clampPercent(Integer percent) {
        if (percent == null) return 0;
        return Math.max(0, Math.min(100, percent));
    }

    /**
     * 拷贝模板为脱离托管的快照，供审计字段对比（防止 merge 原地覆盖旧值）。
     * 只拷贝审计关心的字段。
     */
    private ReportTemplate snapshotForAudit(ReportTemplate source) {
        ReportTemplate snap = new ReportTemplate();
        snap.setId(source.getId());
        snap.setTemplateCode(source.getTemplateCode());
        snap.setTemplateName(source.getTemplateName());
        snap.setCategory(source.getCategory());
        snap.setHtmlContent(source.getHtmlContent());
        snap.setCssContent(source.getCssContent());
        snap.setDataSourceConfig(source.getDataSourceConfig());
        snap.setAiSchema(source.getAiSchema());
        snap.setVersion(source.getVersion());
        snap.setStatus(source.getStatus());
        snap.setVersionGrayPercent(source.getVersionGrayPercent());
        snap.setAgentGrayPercent(source.getAgentGrayPercent());
        return snap;
    }
}
