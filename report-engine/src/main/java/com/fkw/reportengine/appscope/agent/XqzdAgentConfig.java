package com.fkw.reportengine.appscope.agent;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 学情诊断 Agent Bean 注册（配置驱动，TASK-203）。
 *
 * <p>7 个板块级 Agent 资产全部由 {@link GenericPromptAgent} 承载，agentCode 即 Bean 名，
 * 由 {@link AgentRegistry} 自动收集（agentCode → ReportAgent）。
 * prompt 模板来自 {@link XqzdPromptCatalog}（v1 常量，promptVersion=1）。
 *
 * <p>Agent 集合是模板 agent_config 的挂配项，跨报告复用
 * （D1 挂 score_analysis+diagnosis+improve+plan，D2 挂 score_analysis+gap+improve+plan，
 * D3 挂 score_analysis+improve+plan，D4 挂 score_analysis+weakness+improve+major+plan）；
 * `xqzd_interest` 预留不注册。
 *
 * <p>代码类数量 ≤ 1（仅配置类），其余为配置数据。
 * <p>构造直接用 {@code new GenericPromptAgent(code, catalog.promptFor(code), gateway)}
 * ——不调用 {@code GenericPromptAgent.of()}（其按 agentCode 前缀路由 catalog，新模块避免扩展共享文件）。
 * <p>仅在存在 ModelGateway Bean 时注册（agentscope.enabled=false 时跳过，避免启动失败）。
 */
@Configuration
@ConditionalOnBean(ModelGateway.class)
public class XqzdAgentConfig {

    /** 7 个学情诊断 Agent 资产（注册数 7，各模板按 agent_config 挂配 3-5 个；xqzd_interest 预留不注册） */
    public static final List<String> XQZD_AGENT_CODES = List.of(
            "xqzd_score_analysis",
            "xqzd_diagnosis",
            "xqzd_weakness",
            "xqzd_gap",
            "xqzd_improve",
            "xqzd_major",
            "xqzd_plan");

    @Bean("xqzd_score_analysis")
    public ReportAgent xqzdScoreAnalysis(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_score_analysis",
                XqzdPromptCatalog.promptFor("xqzd_score_analysis"), gateway);
    }

    @Bean("xqzd_diagnosis")
    public ReportAgent xqzdDiagnosis(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_diagnosis",
                XqzdPromptCatalog.promptFor("xqzd_diagnosis"), gateway);
    }

    @Bean("xqzd_weakness")
    public ReportAgent xqzdWeakness(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_weakness",
                XqzdPromptCatalog.promptFor("xqzd_weakness"), gateway);
    }

    @Bean("xqzd_gap")
    public ReportAgent xqzdGap(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_gap",
                XqzdPromptCatalog.promptFor("xqzd_gap"), gateway);
    }

    @Bean("xqzd_improve")
    public ReportAgent xqzdImprove(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_improve",
                XqzdPromptCatalog.promptFor("xqzd_improve"), gateway);
    }

    @Bean("xqzd_major")
    public ReportAgent xqzdMajor(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_major",
                XqzdPromptCatalog.promptFor("xqzd_major"), gateway);
    }

    @Bean("xqzd_plan")
    public ReportAgent xqzdPlan(ModelGateway gateway) {
        return new GenericPromptAgent("xqzd_plan",
                XqzdPromptCatalog.promptFor("xqzd_plan"), gateway);
    }
}
