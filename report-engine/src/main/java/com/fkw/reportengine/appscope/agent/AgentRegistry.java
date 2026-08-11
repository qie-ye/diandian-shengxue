package com.fkw.reportengine.appscope.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 注册表 — agentCode → ReportAgent，Spring 自动收集。
 *
 * <p>实现约定：各 ReportAgent 以 {@code @Component("<agentCode>")} 声明，
 * 本类注入 {@code List<ReportAgent>} 后在 {@link #init()} 建索引。
 */
@Slf4j
@Component
public class AgentRegistry {

    private final Map<String, ReportAgent> agents = new ConcurrentHashMap<>();
    private final List<ReportAgent> agentList;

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
            log.info("[AgentRegistry] 注册 Agent: {}", code);
        }
        log.info("[AgentRegistry] 共注册 {} 个 Agent", agents.size());
    }

    /** 获取 Agent；未注册时返回 null */
    public ReportAgent get(String agentCode) {
        return agents.get(agentCode);
    }

    /**
     * 获取 Agent；未注册时抛明确异常（含 code，便于排查配置与注册不一致）。
     */
    public ReportAgent required(String agentCode) {
        ReportAgent agent = agents.get(agentCode);
        if (agent == null) {
            throw new IllegalStateException("Agent 未注册: " + agentCode
                    + "（请检查 @Component(agentCode) 或 agent_config 配置）");
        }
        return agent;
    }

    public Map<String, ReportAgent> getAll() {
        return agents;
    }
}
