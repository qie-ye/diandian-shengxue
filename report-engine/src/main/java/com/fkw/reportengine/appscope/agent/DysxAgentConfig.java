package com.fkw.reportengine.appscope.agent;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 多元升学 Agent Bean 注册（配置驱动，TASK-203）。
 *
 * <p>6 个板块级 Agent 资产全部由 {@link GenericPromptAgent} 承载，agentCode 即 Bean 名，
 * 由 {@link AgentRegistry} 自动收集（agentCode → ReportAgent）。
 * prompt 模板来自 {@link DysxPromptCatalog}（v1 常量，promptVersion=1）。
 *
 * <p>Agent 集合是模板 agent_config 的挂配项，跨报告复用（C1 挂 overview+profile+score+plan，
 * C2/C3 挂 interp+profile+(score)+policy+plan，C4 挂 interp+profile+plan）；
 * `dysx_pathway_compare` 预留不注册。
 *
 * <p>代码类数量 ≤ 1（仅配置类），其余为配置数据。
 * <p>构造直接用 {@code new GenericPromptAgent(code, catalog.promptFor(code), gateway)}
 * ——不调用 {@code GenericPromptAgent.of()}（其按 agentCode 前缀路由 catalog，新模块避免扩展共享文件）。
 * <p>仅在存在 ModelGateway Bean 时注册（agentscope.enabled=false 时跳过，避免启动失败）。
 */
@Configuration
@ConditionalOnBean(ModelGateway.class)
public class DysxAgentConfig {

    /** 6 个多元升学 Agent 资产（注册数 6，各模板按 agent_config 挂配 3-5 个） */
    public static final List<String> DYSX_AGENT_CODES = List.of(
            "dysx_pathway_overview",
            "dysx_pathway_interp",
            "dysx_profile_analysis",
            "dysx_score_analysis",
            "dysx_policy",
            "dysx_plan");

    @Bean("dysx_pathway_overview")
    public ReportAgent dysxPathwayOverview(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_pathway_overview",
                DysxPromptCatalog.promptFor("dysx_pathway_overview"), gateway);
    }

    @Bean("dysx_pathway_interp")
    public ReportAgent dysxPathwayInterp(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_pathway_interp",
                DysxPromptCatalog.promptFor("dysx_pathway_interp"), gateway);
    }

    @Bean("dysx_profile_analysis")
    public ReportAgent dysxProfileAnalysis(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_profile_analysis",
                DysxPromptCatalog.promptFor("dysx_profile_analysis"), gateway);
    }

    @Bean("dysx_score_analysis")
    public ReportAgent dysxScoreAnalysis(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_score_analysis",
                DysxPromptCatalog.promptFor("dysx_score_analysis"), gateway);
    }

    @Bean("dysx_policy")
    public ReportAgent dysxPolicy(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_policy",
                DysxPromptCatalog.promptFor("dysx_policy"), gateway);
    }

    @Bean("dysx_plan")
    public ReportAgent dysxPlan(ModelGateway gateway) {
        return new GenericPromptAgent("dysx_plan",
                DysxPromptCatalog.promptFor("dysx_plan"), gateway);
    }
}
