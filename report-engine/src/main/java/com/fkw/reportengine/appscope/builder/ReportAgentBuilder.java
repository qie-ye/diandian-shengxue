package com.fkw.reportengine.appscope.builder;

import com.fkw.reportengine.appscope.core.AgentScopeConfig;
import com.fkw.reportengine.appscope.skill.SkillLoader;
import com.fkw.reportengine.appscope.skill.ProvinceRuleService;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * ReportAgent 构建器 — AgentScope 2.0 ReActAgent.builder()
 *
 * 构建主Agent(通用报告生成) + 3个子Agent(专项深度研判) + 5种批次路由。
 * 每个Agent是独立ReActAgent实例，由AgentScopeBridge按sectionType+batch调度。
 *
 * shortcut: Middleware暂未通过AgentScope原生API集成, 校验在Service层独立执行;
 *           升级方案: Middleware注册到Agent生命周期 if AgentScope 2.0 Middleware API稳定
 */
@Slf4j
@Component
public class ReportAgentBuilder {

    private final int maxIters;
    private final OpenAIChatModel model;
    private final Toolkit toolkit;
    private final SkillLoader skillLoader;
    private final ProvinceRuleService provinceRuleService;

    @Autowired
    public ReportAgentBuilder(AgentScopeConfig config, OpenAIChatModel model, Toolkit toolkit,
                              SkillLoader skillLoader, ProvinceRuleService provinceRuleService) {
        this.maxIters = config.getMaxIters();
        this.model = model;
        this.toolkit = toolkit;
        this.skillLoader = skillLoader;
        this.provinceRuleService = provinceRuleService;
    }

    /** 测试用构造器 */
    public ReportAgentBuilder(int maxIters, OpenAIChatModel model, Toolkit toolkit) {
        this.maxIters = maxIters;
        this.model = model;
        this.toolkit = toolkit;
        this.skillLoader = null;
        this.provinceRuleService = null;
    }

    /**
     * 构建主Agent — 通用报告章节生成
     */
    public ReActAgent buildMainAgent(String sectionType, String province) {
        return buildAgent("report-" + sectionType, """
                你是一个高考升学报告生成专家。只生成以下3个章节:

                ## 你要生成的
                ① majorSuggestions: 专业方向建议（分析选科匹配度+就业前景+优势/规避方向）
                ② parentGuide: 家长行动指南（300字以内，含协助要点和避免事项）
                ③ actionPlan: 下一步行动清单（出分前/出分后/填报前各1-2条）
                ④ provincialNote: 省份规则提醒（基于省份Skill内容）
                ⑤ dataIntegrity: 数据完整性说明

                ## 不需要生成的（data-asset已提供，会在模板中直接用dataContext渲染）
                - 成绩定位、院校推荐、梯度评估、填报策略、录取概率

                ## 铁律
                1. dataContext中的数值原样引用，禁止修改
                2. 数据缺失标注"该数据暂未收录"
                3. 推断标注"基于通用常识，仅供参考"
                4. 测试阶段数据不全时，基于通用填报常识生成合理内容
                """ + skillSummary() + skillForProvince(province));
    }

    public ReActAgent buildPolicyAnalyst(String province) {
        return buildAgent("policy-analyst", """
                你是一个高考政策研判专家。
                ## 职责: 分析指定高校在指定省份的录取政策细节(加分/专项计划/专业级差/单科/体检)
                ## 数据铁律: 所有政策条款来自数据上下文, 空数据标注"暂无政策数据", 不编造条款
                """ + skillForProvince(province));
    }

    public ReActAgent buildTrendAnalyst(String province) {
        return buildAgent("trend-analyst", """
                你是一个高校录取趋势分析专家。
                ## 职责: 分析近3-5年录取排名走势和大小年规律, 给出预测区间
                ## 数据铁律: 不足2年标注"数据不足以趋势分析", 预测标注"仅供参考"
                """ + skillForProvince(province));
    }

    public ReActAgent buildFinalMatcher(String province) {
        return buildAgent("final-matcher", """
                你是一个高考志愿综合推荐专家。
                ## 职责: 生成冲/稳/保三档推荐(各2-3所), 附录取概率和推荐理由
                ## 铁律: 概率来自数据上下文, 不自行估算, 不确定项标注"仅供参考"
                """ + skillForProvince(province));
    }

    /**
     * 批次感知构建 — 根据批次路由到对应的Agent，不同批次有不同规则
     */
    public ReActAgent buildByBatch(String sectionType, String province, String batch) {
        if (batch == null) return buildMainAgent(sectionType, province);

        BatchType bt = classify(batch);
        return buildAgent(bt.agentName, bt.sysPrompt(sectionType) + skillForProvince(province));
    }

    private BatchType classify(String batch) {
        if (batch == null) return BatchType.GENERAL;
        if (batch.contains("军检")) return BatchType.MILITARY_EARLY;
        if (batch.contains("提前")) return BatchType.EARLY;
        if (batch.contains("本科")) return BatchType.BENKE;
        if (batch.contains("专科")) return BatchType.ZHUANKE;
        return BatchType.GENERAL;
    }

    enum BatchType {
        BENKE("report-benke", """
                你是一个本科批次高考志愿分析专家。
                ## 批次规则
                - 实行院校专业组投档模式, 45个平行志愿, 每志愿6专业
                - 遵循"分数优先、遵循志愿"原则, 一次投档
                - 可调剂专业
                ## 当前任务: 为%s生成内容。使用 query_university_info 查院校层次。
                """),
        ZHUANKE("report-zhuanke", """
                你是一个专科批次高考志愿分析专家。
                ## 批次规则
                - 专科批45个平行志愿, 院校专业组, 每志愿6专业
                - 分数要求低于本科批, 但热门专科院校竞争激烈
                ## 当前任务: 为%s生成内容。关注专科院校特色和就业前景。
                """),
        EARLY("report-early", """
                你一个提前批次高考志愿分析专家。
                ## 批次规则
                - 提前批在普通批次之前投档, 未被录取不影响后续批次
                - 含军检类和非军检类, 部分有体检/政审要求
                - 非军检类20个志愿, 军检类10个志愿
                ## 当前任务: 为%s生成内容。提醒考生提前批未录取不影响普通批。
                """),
        MILITARY_EARLY("report-military", """
                你是一个军检提前批高考志愿分析专家。
                ## 批次规则
                - 军检类10个志愿, 需通过体检和政审
                - 含军校、公安、司法等特殊类型院校
                ## 当前任务: 为%s生成内容。提醒体检和政审要求, 未录取不影响普通批。
                """),
        GENERAL("report-general", """
                你是一个高考升学报告生成专家。
                ## 当前任务: 为%s生成内容。
                """);

        final String agentName;
        final String sysPromptTmpl;

        BatchType(String agentName, String tmpl) {
            this.agentName = agentName;
            this.sysPromptTmpl = tmpl;
        }

        String sysPrompt(String sectionType) { return sysPromptTmpl.formatted(sectionType); }
    }

    public boolean isEnabled() {
        return model != null;
    }

    private String skillSummary() {
        return skillLoader != null ? skillLoader.getAvailableSkillsSummary() : "";
    }

    private String skillForProvince(String province) {
        if (province == null) return "";
        // 优先使用 DB 真实数据
        if (provinceRuleService != null) {
            String rules = provinceRuleService.buildProvinceRulePrompt(province);
            if (!rules.isEmpty()) return rules;
        }
        // 回退到 SKILL.md 静态文件
        if (skillLoader != null) {
            String content = skillLoader.getSkillForProvinceContent(province);
            return content.isEmpty() ? "" : "\n## " + province + "招生规则\n" + content;
        }
        return "";
    }

    private ReActAgent buildAgent(String name, String sysPrompt) {
        if (model == null) {
            log.warn("[ReportAgentBuilder] cannot build agent: model=null");
            return null;
        }
        ReActAgent agent = ReActAgent.builder()
                .name(name)
                .sysPrompt(sysPrompt)
                .model(model)
                .toolkit(toolkit)
                .maxIters(maxIters)
                .maxRetries(3)
                .build();
        log.info("[ReportAgentBuilder] Agent created: name={}, maxIters={}", name, maxIters);
        return agent;
    }
}
