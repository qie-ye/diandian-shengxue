package com.fkw.reportengine.appscope.agent;

import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.fkw.reportengine.repository.AgentPromptVersionRepository;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 提示词运行时解析器 — DB 发布版优先，Catalog 兜底。
 *
 * <p>解析顺序（实施计划拍板 #2/#3/#5）：
 * <pre>
 *   resolve(agentCode) {
 *     缓存 → DB 主表（t_agent_prompt 当前发布版）
 *       → 找到：content + versionId（版本表自增 id，归因用）
 *       → 未找到/DB 异常：Catalog 常量 + versionId=0（warn）
 *     拼接全局约束：Redis report:config:prompt-global-constraints → Code 常量 GLOBAL_OUTPUT_CONSTRAINTS（兜底）
 *   }
 * </pre>
 *
 * <p><b>故障语义</b>：提示词存储故障不允许导致任务失败 —— DB 异常一律回退 Catalog + warn；
 * publish/rollback 后由 AgentPromptService 调用 {@link #evict(String)} 失效本实例缓存
 * （多实例窗口已接受，与 generation-time 一致）。
 *
 * <p><b>拍板 #2</b>：全局约束对全部 25 个 agent 拼接（Dysx 补齐）。
 * <p><b>拍板 #3</b>：归因记版本表自增 id（versionId），INT 类型不变。
 */
@Slf4j
@Component
public class PromptResolver {

    /** Redis key：全局输出约束（可运营编辑，拍板 #2） */
    public static final String GLOBAL_CONSTRAINTS_REDIS_KEY = "report:config:prompt-global-constraints";

    /** Code 常量兜底：全局输出约束 */
    private static final String FALLBACK_GLOBAL_CONSTRAINTS = SxpgPromptCatalog.GLOBAL_OUTPUT_CONSTRAINTS;

    private final AgentPromptRepository promptRepository;
    private final AgentPromptVersionRepository versionRepository;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    /** 专家知识底座装载器（V1.1；可选注入，单测/无专家包环境为 null 不影响解析） */
    @Autowired(required = false)
    private ExpertPackageService expertPackageService;

    /** 本实例缓存：agentCode → ResolvedPrompt（发布后失效） */
    private final com.github.benmanes.caffeine.cache.Cache<String, ResolvedPrompt> cache =
            Caffeine.newBuilder().maximumSize(200).expireAfterWrite(30, TimeUnit.SECONDS).build();

    /** 全局约束缓存（30s） */
    private final com.github.benmanes.caffeine.cache.Cache<String, String> constraintCache =
            Caffeine.newBuilder().maximumSize(1).expireAfterWrite(30, TimeUnit.SECONDS).build();

    public PromptResolver(AgentPromptRepository promptRepository,
                          AgentPromptVersionRepository versionRepository) {
        this.promptRepository = promptRepository;
        this.versionRepository = versionRepository;
    }

    /**
     * 解析 agentCode 对应的提示词（正文 + 全局约束拼接）。
     *
     * @return 解析结果（content = 完整 systemPrompt，versionId = 版本表自增 id，未命中 DB 为 0）
     */
    public ResolvedPrompt resolve(String agentCode) {
        ResolvedPrompt cached = cache.getIfPresent(agentCode);
        if (cached != null) return cached;

        ResolvedPrompt prompt = loadFromDb(agentCode);
        if (prompt == null) {
            // Catalog 兜底（含全局约束——Catalog 的 promptFor 已拼接）
            String content = CatalogPromptResolver.promptFor(agentCode);
            if (content == null) {
                log.warn("[PromptResolver] 未找到 agentCode 提示词: {}（DB 与 Catalog 均缺失）", agentCode);
                content = "你是一个报告生成助手。\n请基于提供的数据生成对应内容。";
            }
            prompt = new ResolvedPrompt(content, 0);
            log.warn("[PromptResolver] agent {} 走 Catalog 兜底（DB 无发布版）", agentCode);
        }
        // V1.1 专家知识底座：按 agent 的 DB role 把专家包作为 System Prompt 最前端前缀注入
        if (expertPackageService != null) {
            String injected = expertPackageService.prepend(agentCode, prompt.content());
            if (injected != prompt.content()) {
                prompt = new ResolvedPrompt(injected, prompt.versionId());
            }
        }
        cache.put(agentCode, prompt);
        return prompt;
    }

    /**
     * 失效本实例缓存（publish/rollback/约束更新后调用）。
     */
    public void evict(String agentCode) {
        cache.invalidate(agentCode);
        constraintCache.invalidateAll();
    }

    /**
     * 解析全局输出约束（Redis 优先，Code 常量兜底）——供提示词对比时对草稿拼接同一约束。
     */
    public String globalConstraints() {
        return resolveGlobalConstraints();
    }

    /**
     * 失效全部缓存。
     */
    public void evictAll() {
        cache.invalidateAll();
        constraintCache.invalidateAll();
    }

    // ============================================================
    //  内部
    // ============================================================

    private ResolvedPrompt loadFromDb(String agentCode) {
        try {
            var promptOpt = promptRepository.findByAgentCode(agentCode);
            if (promptOpt.isEmpty()) {
                return null;
            }
            AgentPrompt p = promptOpt.get();
            // 版本 id（归因用）：主表当前 version → 版本表查自增 id
            int versionId = resolveVersionId(p.getAgentCode(), p.getVersion());
            String constraints = resolveGlobalConstraints();
            String full = p.getContent() + "\n\n" + constraints;
            return new ResolvedPrompt(full, versionId);
        } catch (Exception e) {
            log.warn("[PromptResolver] DB 读取失败，回退 Catalog: agentCode={}, error={}",
                    agentCode, e.getMessage());
            return null;
        }
    }

    private int resolveVersionId(String agentCode, String version) {
        try {
            return versionRepository.findByAgentCodeAndVersion(agentCode, version)
                    .map(v -> v.getId().intValue())
                    .orElse(0);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 全局约束：Redis 优先，缺失/异常回退 Code 常量（拍板 #2）。
     */
    private String resolveGlobalConstraints() {
        String cached = constraintCache.getIfPresent("constraints");
        if (cached != null) return cached;

        String constraints = null;
        if (redisTemplate != null) {
            try {
                constraints = redisTemplate.opsForValue().get(GLOBAL_CONSTRAINTS_REDIS_KEY);
            } catch (Exception e) {
                log.warn("[PromptResolver] 读取 Redis 全局约束失败，回退 Code 常量: {}", e.getMessage());
            }
        }
        if (constraints == null || constraints.isBlank()) {
            constraints = FALLBACK_GLOBAL_CONSTRAINTS;
        }
        constraintCache.put("constraints", constraints);
        return constraints;
    }

    /** 解析结果载体 */
    public record ResolvedPrompt(String content, int versionId) {}
}
