package com.fkw.reportengine.appscope.agent;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 升学评估 Agent Bean 注册（配置驱动）。
 *
 * <p>7 个 Agent 全部由 {@link GenericPromptAgent} 承载，agentCode 即 Bean 名，
 * 由 {@link AgentRegistry} 自动收集（agentCode → ReportAgent）。
 * prompt 模板来自 {@link SxpgPromptCatalog}（v1 常量，promptVersion=1）。
 *
 * <p>代码类数量 ≤ 2（规则：GenericPromptAgent + AgentScopeModelGateway），其余为配置数据。
 * <p>仅在存在 ModelGateway Bean 时注册（agentscope.enabled=false 时跳过，避免启动失败）。
 */
@Configuration
@ConditionalOnBean(ModelGateway.class)
public class SxpgAgentConfig {

    /** 7 个升学评估 Agent 的 agentCode */
    public static final List<String> SXPG_AGENT_CODES = List.of(
            "sxpg_positioning", "sxpg_score_analysis", "sxpg_policy",
            "sxpg_subject_analysis", "sxpg_subject_preview",
            "sxpg_college_recommend", "sxpg_advice");

    @Bean("sxpg_positioning")
    public ReportAgent sxpgPositioning(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_positioning", resolver, gateway);
    }

    @Bean("sxpg_score_analysis")
    public ReportAgent sxpgScoreAnalysis(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_score_analysis", resolver, gateway);
    }

    @Bean("sxpg_policy")
    public ReportAgent sxpgPolicy(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_policy", resolver, gateway);
    }

    @Bean("sxpg_subject_analysis")
    public ReportAgent sxpgSubjectAnalysis(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_subject_analysis", resolver, gateway);
    }

    @Bean("sxpg_subject_preview")
    public ReportAgent sxpgSubjectPreview(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_subject_preview", resolver, gateway);
    }

    @Bean("sxpg_college_recommend")
    public ReportAgent sxpgCollegeRecommend(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_college_recommend", resolver, gateway);
    }

    @Bean("sxpg_advice")
    public ReportAgent sxpgAdvice(PromptResolver resolver, ModelGateway gateway) {
        return GenericPromptAgent.of("sxpg_advice", resolver, gateway);
    }
}
