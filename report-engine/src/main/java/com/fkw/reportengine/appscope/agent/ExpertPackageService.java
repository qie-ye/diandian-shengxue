package com.fkw.reportengine.appscope.agent;

import com.fkw.reportengine.entity.AgentPrompt;
import com.fkw.reportengine.repository.AgentPromptRepository;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 专家知识底座 · 装载机制（V1.1 步骤②运行时前缀注入）。
 *
 * <p>职责：启动时从 classpath 加载 5 个角色专家包（expert/principles_cases_AG01~05.md，
 * 内容由业务团队按 V1.1 SOP 填写），在 Agent 执行前按该 agent 的 DB role
 * （t_agent_prompt.role，取值 AG-01~05）把对应专家包作为 <b>System Prompt 最前端前缀</b>拼接。
 *
 * <p><b>配置驱动（红线 #1）</b>：agentCode→role 映射不写死在代码里，而是读 DB role 列；
 * role→专家包 的映射是常量角色集合（AG-01~05），非业务分支。
 *
 * <p><b>空壳语义</b>：专家包未填写（含占位符"请填写"）或 agent 未分配角色时原样返回，
 * 零副作用——机制先行，内容由业务团队补齐后自动生效。
 *
 * <p><b>注入点</b>：{@link PromptResolver#resolve(String)}（DB 与 Catalog 两路径的汇聚处），
 * 单点覆盖 GenericPromptAgent / 动态注册 agent / Catalog 兜底；老链路
 * （ReportAgentBuilder 直读 DB 的 zy_*）为后续接入点。
 */
@Slf4j
@Component
public class ExpertPackageService {

    private static final String RESOURCE_PREFIX = "expert/principles_cases_";
    private static final Set<String> ROLES = Set.of("AG-01", "AG-02", "AG-03", "AG-04", "AG-05");

    /** 空白模板占位标记：含此标记视为"未填写"，不注入 */
    private static final String PLACEHOLDER_MARKER = "请填写";

    /** 角色 → 专家包内容（启动时加载；测试可覆盖） */
    private final Map<String, String> packages = new ConcurrentHashMap<>();

    /** agentCode → role（30s 缓存；与 PromptResolver 的 30s resolve 缓存节奏一致） */
    private final com.github.benmanes.caffeine.cache.Cache<String, String> roleCache =
            Caffeine.newBuilder().maximumSize(200).expireAfterWrite(30, TimeUnit.SECONDS).build();

    @Autowired(required = false)
    private AgentPromptRepository agentPromptRepository;

    /** 专家包可写来源（V123 表；NULL 时回退内置模板） */
    @Autowired(required = false)
    private com.fkw.reportengine.repository.ExpertPackageRepository expertPackageRepository;

    /** 专家包注入开关的 Redis key（默认开；关=只走 DB 提示词，不注入专家包前缀，用于 A/B 对比） */
    public static final String INJECT_ENABLED_REDIS_KEY = "report:config:expert-inject-enabled";

    @Autowired(required = false)
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    /** 专家包注入是否开启（Redis 优先，缺失默认 true） */
    public boolean isInjectEnabled() {
        if (redisTemplate != null) {
            try {
                String v = redisTemplate.opsForValue().get(INJECT_ENABLED_REDIS_KEY);
                if (v != null && !v.isBlank()) {
                    return !"false".equalsIgnoreCase(v.trim()) && !"0".equals(v.trim());
                }
            } catch (Exception e) {
                log.warn("[ExpertPackage] 读取注入开关失败(按开启处理): {}", e.getMessage());
            }
        }
        return true;
    }

    /** 设置专家包注入开关（写 Redis；返回实际生效值） */
    public boolean setInjectEnabled(boolean enabled) {
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(INJECT_ENABLED_REDIS_KEY, enabled ? "true" : "false");
            } catch (Exception e) {
                log.warn("[ExpertPackage] 写入注入开关失败: {}", e.getMessage());
            }
        }
        log.info("[ExpertPackage] 专家包注入开关 -> {}", enabled ? "开启" : "关闭");
        return isInjectEnabled();
    }

    @PostConstruct
    public void load() {
        for (String role : ROLES) {
            String content = loadEffective(role);
            packages.put(role, content == null ? "" : content);
            log.info("[ExpertPackage] 专家包加载: {} 来源={} ({} 字符, 含占位符={})", role, sourceOf(role),
                    content == null ? 0 : content.length(),
                    content != null && content.contains(PLACEHOLDER_MARKER));
        }
    }

    /** 生效内容：DB 非空优先，否则内置模板（classpath） */
    private String loadEffective(String role) {
        if (expertPackageRepository != null) {
            try {
                var row = expertPackageRepository.findByRole(role);
                if (row.isPresent() && row.get().getContent() != null && !row.get().getContent().isBlank()) {
                    return row.get().getContent().trim();
                }
            } catch (Exception e) {
                log.warn("[ExpertPackage] DB 读取失败(回退内置模板): role={} error={}", role, e.getMessage());
            }
        }
        return builtinContent(role);
    }

    /** 内置模板内容（classpath resources/expert/*.md）。
     *  <p>文件名为无连字符的 AG01~AG05（V1.1 §步骤①规格），角色常量为 AG-01~AG-05，
     *  拼接文件名时去掉连字符，避免路径不匹配导致内置模板静默缺失。 */
    private String builtinContent(String role) {
        String file = RESOURCE_PREFIX + (role == null ? role : role.replace("-", "")) + ".md";
        try (var in = getClass().getClassLoader().getResourceAsStream(file)) {
            if (in == null) {
                log.warn("[ExpertPackage] 内置模板未找到: {}（请确认 resources/expert/ 下有对应文件）", file);
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            log.warn("[ExpertPackage] 内置模板读取失败: role={} error={}", role, e.getMessage());
            return null;
        }
    }

    /** 当前生效内容（DB 或内置模板） */
    public String contentFor(String role) {
        return packages.get(role);
    }

    /** 当前来源：db=管理端已编辑，builtin=内置模板 */
    public String sourceOf(String role) {
        if (expertPackageRepository != null) {
            try {
                var row = expertPackageRepository.findByRole(role);
                if (row.isPresent() && row.get().getContent() != null && !row.get().getContent().isBlank()) {
                    return "db";
                }
            } catch (Exception ignored) {
                // 读取失败按内置处理
            }
        }
        return "builtin";
    }

    /** 内置模板内容（管理端"查看内置模板"） */
    public String builtinOf(String role) {
        return builtinContent(role);
    }

    /** 管理端保存/重置后热重载单角色专家包（无需重启） */
    public void reloadRole(String role) {
        String content = loadEffective(role);
        packages.put(role, content == null ? "" : content);
        log.info("[ExpertPackage] 专家包重载: role={} 来源={} ({} 字符)", role, sourceOf(role),
                content == null ? 0 : content.length());
    }

    /**
     * 注入专家包前缀。
     *
     * <p>无角色 / 专家包未填写（含占位符）/ 加载失败 → 原样返回，零副作用。
     *
     * @param agentCode    agent 编码（用于查 DB role）
     * @param systemPrompt 已解析的 System Prompt
     * @return 注入专家包后的 System Prompt（无注入时原样）
     */
    public String prepend(String agentCode, String systemPrompt) {
        if (agentCode == null || systemPrompt == null || systemPrompt.isBlank()) {
            return systemPrompt;
        }
        // A/B 对比开关：关闭则只走 DB 提示词，不注入专家包前缀
        if (!isInjectEnabled()) {
            return systemPrompt;
        }
        String role = resolveRole(agentCode);
        if (role == null || !packages.containsKey(role)) {
            return systemPrompt;
        }
        String pkg = packages.get(role);
        if (pkg == null || pkg.isBlank() || pkg.contains(PLACEHOLDER_MARKER)) {
            return systemPrompt; // 空白/未填写模板不注入
        }
        String combined = pkg + "\n\n" + systemPrompt;
        log.info("[ExpertPackage] 注入专家包 agent={} role={} pkgLen={} sysLen={}", agentCode, role,
                pkg.length(), systemPrompt.length());
        return combined;
    }

    /** 测试/运维覆盖：手工注册某角色专家包（如内容热更后需重启或调本方法） */
    void registerPackage(String role, String content) {
        if (role == null || content == null) return;
        packages.put(role, content);
    }

    /** 已加载专家包数量（测试/观测用） */
    int packageCount() {
        return packages.size();
    }

    /** 测试注入仓库（无 Spring 上下文时） */
    void setAgentPromptRepository(AgentPromptRepository repository) {
        this.agentPromptRepository = repository;
    }

    private String resolveRole(String agentCode) {
        String cached = roleCache.getIfPresent(agentCode);
        if (cached != null) return cached;
        if (agentPromptRepository == null) return null;
        try {
            String role = agentPromptRepository.findByAgentCode(agentCode)
                    .map(AgentPrompt::getRole)
                    .orElse(null);
            if (role != null && !role.isBlank()) {
                roleCache.put(agentCode, role);
            }
            return role;
        } catch (Exception e) {
            log.warn("[ExpertPackage] 角色解析失败(忽略): agent={} error={}", agentCode, e.getMessage());
            return null;
        }
    }
}
