package com.fkw.reportengine.appscope.agent;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 选科沙盘 Agent Bean 注册（配置驱动，TASK-203）。
 *
 * <p>5 个板块级 Agent 资产全部由 {@link GenericPromptAgent} 承载，agentCode 即 Bean 名，
 * 由 {@link AgentRegistry} 自动收集（agentCode → ReportAgent）。
 * prompt 模板来自 {@link XkptPromptCatalog}（v1 常量，promptVersion=1）。
 *
 * <p>Agent 集合是模板 agent_config 的挂配项，跨报告复用（B1/B4 挂 ability+combination+advice，
 * B2 挂 compare+advice，B3 挂 verify+advice）；`xkpt_interest` 预留不注册。
 *
 * <p>代码类数量 ≤ 2（规则：GenericPromptAgent + AgentScopeModelGateway），其余为配置数据。
 * <p>仅在存在 ModelGateway Bean 时注册（agentscope.enabled=false 时跳过，避免启动失败）。
 */
@Configuration
@ConditionalOnBean(ModelGateway.class)
public class XkptAgentConfig {

    /** 5 个选科沙盘 Agent 资产（注册数 5，各模板按 agent_config 挂配 2-3 个） */
    public static final List<String> XKPT_AGENT_CODES = List.of(
            "xkpt_ability_assess",
            "xkpt_combination_recommend",
            "xkpt_combination_compare",
            "xkpt_post_verify",
            "xkpt_advice");

    @Bean("xkpt_ability_assess")
    public ReportAgent xkptAbilityAssess(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("xkpt_ability_assess", resolver, gateway);
    }

    @Bean("xkpt_combination_recommend")
    public ReportAgent xkptCombinationRecommend(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("xkpt_combination_recommend", resolver, gateway);
    }

    @Bean("xkpt_combination_compare")
    public ReportAgent xkptCombinationCompare(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("xkpt_combination_compare", resolver, gateway);
    }

    @Bean("xkpt_post_verify")
    public ReportAgent xkptPostVerify(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("xkpt_post_verify", resolver, gateway);
    }

    @Bean("xkpt_advice")
    public ReportAgent xkptAdvice(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("xkpt_advice", resolver, gateway);
    }
}
