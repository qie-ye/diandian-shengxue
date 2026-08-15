package com.fkw.reportengine.appscope.agent;

import com.fkw.reportengine.repository.AgentPromptRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 注册表 — agentCode → ReportAgent。
 *
 * <p>静态部分：Spring 自动收集（各 ReportAgent 以 {@code @Component("<agentCode>")} 声明）。
 * <p><b>动态部分（阶段 A）</b>：新建智能体（DB 入库）可被热加载——
 * {@link #required(String)} 查不到时，若 {@link PromptResolver} 能从 DB 解析出该 agent 的提示词，
 * 则动态创建 {@link GenericPromptAgent} 实例并缓存，无需重启即可被模板 agent_config 识别。
 * 引擎启动时 {@link #refreshDynamic()} 从 DB 全量注册（含新建 agent）。
 */
@Slf4j
@Component
public class AgentRegistry {

    private final Map<String, ReportAgent> agents = new ConcurrentHashMap<>();
    private final List<ReportAgent> agentList;

    /** 运行时提示词解析器（动态 agent 需要；无 DB/单测环境可为 null） */
    @Autowired(required = false)
    private PromptResolver promptResolver;

    /** 模型网关（动态 agent 需要；无 DB/单测环境可为 null） */
    @Autowired(required = false)
    private ModelGateway modelGateway;

    /** 提示词主表（动态 agent 清单来源；可为 null） */
    @Autowired(required = false)
    private AgentPromptRepository agentPromptRepository;

    public AgentRegistry(List<ReportAgent> agentList) {
        this.agentList = agentList;
    }

    @PostConstruct
    public void init() {
        for (ReportAgent agent : agentList) {
            String code = agent.agentCode();
            if (code == null || code.isBlank()) {
                log.warn("[AgentRegistry] Agent 缺少 agentCode: {}", agent.getClass().getSimpleName());
                continue;
            }
            agents.put(code, agent);
        }
        log.info("[AgentRegistry] 静态注册 {} 个 Agent", agents.size());
        // 动态注册 DB 中的全部 agent（含新建智能体）
        int dynamic = refreshDynamic();
        log.info("[AgentRegistry] 共 {} 个 Agent（含动态 {}）", agents.size(), dynamic);
    }

    /**
     * 从 DB 全量刷新动态 agent（引擎启动 / 手动调用）。
     *
     * @return 本次动态新增数量
     */
    public int refreshDynamic() {
        if (promptResolver == null || agentPromptRepository == null) return 0;
        int added = 0;
        try {
            List<com.fkw.reportengine.entity.AgentPrompt> prompts = agentPromptRepository.findAll();
            for (com.fkw.reportengine.entity.AgentPrompt p : prompts) {
                String code = p.getAgentCode();
                if (code == null || code.isBlank()) continue;
                if (!agents.containsKey(code) && promptResolver.resolve(code) != null) {
                    agents.put(code, new GenericPromptAgent(code, promptResolver, modelGateway));
                    added++;
                    log.info("[AgentRegistry] 动态注册 Agent: {}", code);
                }
            }
        } catch (Exception e) {
            log.warn("[AgentRegistry] 动态注册失败(非致命): {}", e.getMessage());
        }
        return added;
    }

    /** 获取 Agent；未注册时返回 null */
    public ReportAgent get(String agentCode) {
        return agents.get(agentCode);
    }

    /**
     * 获取 Agent；未注册时尝试动态创建（热加载），仍无则抛明确异常。
     */
    public ReportAgent required(String agentCode) {
        ReportAgent agent = agents.get(agentCode);
        if (agent != null) return agent;

        // 动态创建：DB 有该 agent 的提示词 → GenericPromptAgent
        if (promptResolver != null && modelGateway != null) {
            try {
                PromptResolver.ResolvedPrompt resolved = promptResolver.resolve(agentCode);
                if (resolved != null && resolved.content() != null && !resolved.content().isBlank()) {
                    agent = new GenericPromptAgent(agentCode, promptResolver, modelGateway);
                    agents.put(agentCode, agent);
                    log.info("[AgentRegistry] 动态创建 Agent（热加载）: {}", agentCode);
                    return agent;
                }
            } catch (Exception e) {
                log.warn("[AgentRegistry] 动态创建失败: code={}, error={}", agentCode, e.getMessage());
            }
        }
        throw new IllegalStateException("Agent 未注册: " + agentCode
                + "（请检查 agent_config 配置，或通过提示词管理新建该智能体）");
    }

    public Map<String, ReportAgent> getAll() {
        return agents;
    }
}
