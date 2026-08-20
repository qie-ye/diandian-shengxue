package com.fkw.reportengine.atb;

import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.entity.AtbComponentDefinition;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.fkw.reportengine.repository.AtbComponentDefinitionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DB 版组件定义/agent 契约读取器 — B201 校验器/派生器与 B202 渲染引擎的生产数据源。
 *
 * <p>缓存策略（API 设计 §六.1）：
 * <ul>
 *   <li>组件 payload：≤60s 短缓存；组件发布/回滚/下线后由
 *       {@link #evictComponent} 主动失效（ComponentDefinitionService 调用）；</li>
 *   <li>agent 存在性/契约：≤60s 短缓存；提示词新建/发布由 {@link #evictAgents} 失效
 *       （Agent 发现接口语义是"即时可见"，Controller 侧对该接口调用 evictAgents 保证强即时）。</li>
 * </ul>
 * <p>agent 事实来源 = t_agent_prompt 主表（Schema 拍板 #4，与 AgentRegistry.refreshDynamic 同源）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbComponentDefinitionReader implements ComponentDefinitionReader {

    private static final long CACHE_TTL_MS = 60_000L;

    private final AtbComponentDefinitionRepository definitionRepository;
    private final AgentPromptRepository agentPromptRepository;

    /** componentCode → 缓存条目（payload + 是否已发布快照） */
    private final Map<String, CacheEntry> componentCache = new ConcurrentHashMap<>();

    /**
     * agentCode → output_schema。
     * <p>用 HashMap 而非 ConcurrentHashMap：output_schema=NULL（未声明合法态）需以 null value 表达，
     * CHM 不允许 null value；刷新在 synchronized 内，读端返回拷贝，无并发写。
     */
    private final Map<String, String> agentSchemaCache = new java.util.HashMap<>();
    private final Map<String, Boolean> agentExistsCache = new ConcurrentHashMap<>();
    private volatile long agentsLoadedAt = 0;

    private record CacheEntry(String payload, boolean published, long cachedAt) {}

    // ========== 组件 ==========

    @Override
    public String findPublishedPayload(String componentCode) {
        CacheEntry e = loadComponent(componentCode);
        return e.published() ? e.payload() : null;
    }

    @Override
    public String findAnyPayload(String componentCode) {
        return loadComponent(componentCode).payload();
    }

    private CacheEntry loadComponent(String code) {
        CacheEntry e = componentCache.get(code);
        if (e != null && System.currentTimeMillis() - e.cachedAt() < CACHE_TTL_MS) {
            return e;
        }
        AtbComponentDefinition def = definitionRepository.findByComponentCode(code).orElse(null);
        e = def == null
                ? new CacheEntry(null, false, System.currentTimeMillis())
                : new CacheEntry(def.getPayload(), Integer.valueOf(1).equals(def.getStatus()), System.currentTimeMillis());
        componentCache.put(code, e);
        return e;
    }

    /** 组件发布/回滚/下线后失效（Service 调用） */
    public void evictComponent(String componentCode) {
        componentCache.remove(componentCode);
    }

    // ========== agent ==========

    @Override
    public Map<String, String> agentOutputSchemas() {
        refreshAgentsIfNeeded();
        return new HashMap<>(agentSchemaCache);
    }

    /** agent 存在性缓存直接读（不触发刷新；刷新由 agentExists/agentOutputSchemas 触发） */
    boolean cachedAgentExists(String agentCode) {
        return agentExistsCache.getOrDefault(agentCode, false);
    }

    @Override
    public boolean agentExists(String agentCode) {
        if (agentCode == null || agentCode.isBlank()) {
            return false;
        }
        Boolean cached = agentExistsCache.get(agentCode);
        if (cached != null && System.currentTimeMillis() - agentsLoadedAt < CACHE_TTL_MS) {
            return cached;
        }
        refreshAgentsIfNeeded();
        return agentExistsCache.getOrDefault(agentCode, false);
    }

    /** 全量刷新 agent 缓存（TTL 到期或主动失效触发） */
    private synchronized void refreshAgentsIfNeeded() {
        if (System.currentTimeMillis() - agentsLoadedAt < CACHE_TTL_MS) {
            return;
        }
        try {
            List<AgentPrompt> prompts = agentPromptRepository.findAll();
            Map<String, String> schemas = new java.util.HashMap<>(); // null value 合法（未声明契约）
            Map<String, Boolean> exists = new ConcurrentHashMap<>();
            for (AgentPrompt p : prompts) {
                exists.put(p.getAgentCode(), true);
                schemas.put(p.getAgentCode(), p.getOutputSchema());
            }
            agentSchemaCache.clear();
            agentSchemaCache.putAll(schemas);
            agentExistsCache.clear();
            agentExistsCache.putAll(exists);
            agentsLoadedAt = System.currentTimeMillis();
        } catch (Exception e) {
            log.warn("[DbComponentDefinitionReader] agent 缓存刷新失败(非致命): {}", String.valueOf(e), e);
            agentsLoadedAt = System.currentTimeMillis(); // 防穿透：失败也推进时间戳，下轮再试
        }
    }

    /** 提示词新建/发布后失效（保证 Agent 发现接口即时可见） */
    public void evictAgents() {
        agentsLoadedAt = 0;
    }
}
