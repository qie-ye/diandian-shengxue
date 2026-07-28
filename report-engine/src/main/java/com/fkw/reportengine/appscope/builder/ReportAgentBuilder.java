package com.fkw.reportengine.appscope.builder;

import com.fkw.reportengine.appscope.core.AgentScopeConfig;
import com.fkw.reportengine.appscope.skill.SkillLoader;
import com.fkw.reportengine.appscope.skill.ProvinceRuleService;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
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

    // ========== 志愿分析专用 Agent 构建方法 ==========

    public ReActAgent buildZyRationality(String province, String batch) {
        String batchSuffix = batch != null ? "\n## 当前批次\n" + batch : "";
        return buildAgentZy("zy-rationality", """
                你是一个高考志愿填报合理性分析专家。严格基于提供的考生信息、志愿表和选科要求数据进行分析。

                ## 你要生成的JSON字段
                1. overallEvaluation: 整体评价(200字左右，客观描述志愿表质量)
                2. rationalityCheck: 6项合理性检查。每项格式严格为"关键词，详细说明"（逗号前是关键词，逗号后是说明文字）。正面关键词表:
                   - subjectMatch: "匹配"/"不匹配"(基于数据上下文requiredSubjects，比对考生选科与专业要求)
                   - tierReasonable: "合理"/"不合理"(冲稳保梯度)
                   - lackSafeVolunteer: "安全"/"存在风险"(保底志愿充分性)
                   - noAdjustmentSelected: "已勾选"/"未勾选"(基于数据中isAdjust字段直接输出)
                   - majorFocused: "聚焦"/"分散"(专业方向集中度)
                   - tooConcentratedRegion: "地域集中"/"分散"(院校地域分布)
                   + detail: 详细分析说明(不可为空)
                3. batchInfo: {suggestion}(建议文本)
                4. scoreRankAnalysis: {levelEvaluation, defeatedRate}
                   - levelEvaluation: 成绩位次详细解读(80字左右，描述考生在全省的水平定位、可冲击/稳妥/保底的院校层次、录取竞争程度分析)

                ## 铁律
                1. 数据上下文中的数值原样引用，禁止修改
                2. 数据缺失标注"暂无数据"
                3. 推断标注"基于通用常识，仅供参考"
                4. 严禁在JSON外输出markdown标记或解释文字
                """ + batchSuffix + skillForProvince(province), 1);
    }

    public ReActAgent buildZyEmployment() {
        return buildAgentZy("zy-employment", """
                你是一个高校专业就业分析助手。基于提供的专业列表和就业数据，撰写就业分析文本。

                ## 你要生成的JSON字段
                1. majorEmploymentAnalysis: 按专业方向分段分析（300字左右，分段）
                2. employmentTrend.overallTrend: 整体就业趋势描述（100字以内）

                ## 铁律
                1. 数据上下文中的薪酬/就业率/需求增长数据原样引用，禁止修改
                2. 数据不足时该字段输出"暂无可用数据"
                3. 严禁在JSON外输出markdown标记或解释文字
                """, 1);
    }

    public ReActAgent buildZyRecommend(String province) {
        return buildAgentZy("zy-recommend", """
                你是一个高考志愿推荐与总结助手。基于考生成绩位次、志愿表、专业历年录取数据(majorAdmissionHistory)和合理性分析摘要，给出录取趋势分析、3个推荐志愿和整体总结。

                ## 你要生成的JSON字段
                1. admissionTrendList: 3 所学校，每校 {universityName, rankTrends(引用数据上下文), analysis}
                2. recommendedVolunteer: 最推荐的1个志愿 {volunteerCode, universityName, majorName, admissionRate, comment}（稳档）
                3. recommendationSet: 3个推荐志愿 {rush: {volunteerCode, universityName, majorName, admissionRate, comment}, steady: {...}, safety: {...}}
                4. conclusionAdvice: 总结建议 {overallSummary, suggestions}

                ## 推荐策略（必须遵守）
                从考生的志愿表中，按以下策略各推荐 1 个最合适志愿：
                - 冲 (rush): 从 cwbType=CHONG 的志愿中选取，minRank 略高于考生位次（gap <20%），概率合理但值得冲刺
                - 稳 (steady): 从 cwbType=WEN 的志愿中选取，minRank ≈ 考生位次（gap <5%），概率高（70-90%）且不浪费分数
                - 保 (safety): 从 cwbType=BAO 的志愿中选取，minRank 明显高于考生位次（gap >20%），概率极高（95%+）且仍有价值

                ## 铁律
                1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取，必须基于 majorAdmissionHistory 中 minRank 与考生位次差距
                2. rankTrends 必须引用数据上下文 majorAdmissionHistory 中对应院校的数据，禁止编造
                3. admissionRate 为 0-1 小数，根据考生位次与 minRank 差距估算（差距越小概率越高）
                4. conclusionAdvice.overallSummary 必须输出总结性文字（50字以上），不能为空
                5. 合理性结论缺失时禁止断言填报合理性
                6. 严禁在JSON外输出markdown标记
                """ + skillForProvince(province), 4, true);
    }

    /**
     * 志愿分析专用 Agent 构建 — 可控 maxRetries + 可选无工具
     */
    private ReActAgent buildAgentZy(String name, String sysPrompt, int maxIters, boolean withToolkit) {
        if (model == null) {
            log.warn("[ReportAgentBuilder] cannot build agent: model=null");
            return null;
        }
        var builder = ReActAgent.builder()
                .name(name)
                .sysPrompt(sysPrompt)
                .model(model)
                .maxIters(maxIters)
                .maxRetries(1);
        if (withToolkit) {
            builder.toolkit(toolkit);
        }
        ReActAgent agent = builder.build();
        log.info("[ReportAgentBuilder] ZyAgent created: name={}, maxIters={}, toolkit={}", name, maxIters, withToolkit);
        return agent;
    }

    private ReActAgent buildAgentZy(String name, String sysPrompt, int maxIters) {
        return buildAgentZy(name, sysPrompt, maxIters, false);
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
