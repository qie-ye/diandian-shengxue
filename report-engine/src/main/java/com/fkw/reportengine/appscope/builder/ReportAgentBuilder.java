package com.fkw.reportengine.appscope.builder;

import com.fkw.reportengine.appscope.agent.ExpertPackageService;
import com.fkw.reportengine.appscope.core.AgentScopeConfig;
import com.fkw.reportengine.appscope.skill.ProvinceRuleService;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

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
    private final ProvinceRuleService provinceRuleService;

    /** 提示词库（DB 优先读取志愿分析提示词；无 DB 环境为 null 时走 Java 兜底） */
    @Autowired(required = false)
    private com.fkw.reportengine.repository.AgentPromptRepository promptRepository;

    /** 专家知识底座装载器（V1.1，P1 接线）：志愿老链路（zy_*）同样按角色注入专家包前缀。
     *  可选注入；无 DB / 单测 / 未接线环境为 null 时零副作用。 */
    @Autowired(required = false)
    private ExpertPackageService expertPackageService;

    /** 测试注入：提示词库（无 Spring 上下文时） */
    void setPromptRepository(com.fkw.reportengine.repository.AgentPromptRepository repository) {
        this.promptRepository = repository;
    }

    /** 测试注入：专家包装载器（无 Spring 上下文时） */
    void setExpertPackageService(ExpertPackageService service) {
        this.expertPackageService = service;
    }

    @Autowired
    public ReportAgentBuilder(AgentScopeConfig config, OpenAIChatModel model,
                              @Qualifier("reportToolkit") Toolkit toolkit,
                              ProvinceRuleService provinceRuleService) {
        this.maxIters = config.getMaxIters();
        this.model = model;
        this.toolkit = toolkit;
        this.provinceRuleService = provinceRuleService;
    }

    /** 测试用构造器 */
    public ReportAgentBuilder(int maxIters, OpenAIChatModel model, Toolkit toolkit) {
        this.maxIters = maxIters;
        this.model = model;
        this.toolkit = toolkit;
        this.provinceRuleService = null;
    }

    /**
     * 志愿分析提示词：DB 发布版优先（前端提示词管理可编辑生效），Java 硬编码兜底。
     * 只取主表 content（不含全局约束，与旧链路硬编码行为一致）。
     *
     * <p><b>专家包注入（专家知识底座 V1.1，P1 接线）</b>：与 {@link com.fkw.reportengine.appscope.agent.PromptResolver}
     * 的注入点对齐，解析后按该 agent 的 DB role 调 {@link ExpertPackageService#prepend} 把专家包作为
     * System Prompt 最前端前缀拼接——志愿老链路（zy_rationality/zy_employment/zy_major_insight/zy_recommend）
     * 同样吃到专家知识底座。专家包未填写（含"请填写"占位）/ 角色未分配 / 注入开关关闭 → 原样返回，零副作用
     * （与 ExpertPackageService 空壳语义一致）。
     *
     * @param agentCode    DB 中的 agentCode（如 zy_rationality）
     * @param javaFallback Java 硬编码提示词（DB 缺失/无 DB 环境时使用）
     */
    String zyPrompt(String agentCode, String javaFallback) {
        String content = javaFallback;
        if (promptRepository != null) {
            try {
                var opt = promptRepository.findByAgentCode(agentCode);
                if (opt.isPresent() && opt.get().getContent() != null && !opt.get().getContent().isBlank()) {
                    content = opt.get().getContent();
                }
            } catch (Exception e) {
                log.warn("[ReportAgentBuilder] 读取 DB 提示词失败，回退 Java 硬编码: agentCode={}, error={}",
                        agentCode, e.getMessage());
            }
        }
        // 专家包前缀注入（与 PromptResolver.resolve() 的注入点一致；无角色/未填写/开关关闭 → 原样返回）
        if (expertPackageService != null) {
            String injected = expertPackageService.prepend(agentCode, content);
            if (injected != null) {
                content = injected;
            }
        }
        return content;
    }

    /**
     * 构建主Agent — 通用报告章节生成
     */
    public ReActAgent buildMainAgent(String sectionType, Map<String, Object> dataContext) {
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
                """ + skillSummary() + skillForProvince(dataContext));
    }

    public ReActAgent buildPolicyAnalyst(Map<String, Object> dataContext) {
        return buildAgent("policy-analyst", """
                你是一个高考政策研判专家。
                ## 职责: 分析指定高校在指定省份的录取政策细节(加分/专项计划/专业级差/单科/体检)
                ## 数据铁律: 所有政策条款来自数据上下文, 空数据标注"暂无政策数据", 不编造条款
                """ + skillForProvince(dataContext));
    }

    public ReActAgent buildTrendAnalyst(Map<String, Object> dataContext) {
        return buildAgent("trend-analyst", """
                你是一个高校录取趋势分析专家。
                ## 职责: 分析近3-5年录取排名走势和大小年规律, 给出预测区间
                ## 数据铁律: 不足2年标注"数据不足以趋势分析", 预测标注"仅供参考"
                """ + skillForProvince(dataContext));
    }

    public ReActAgent buildFinalMatcher(Map<String, Object> dataContext) {
        return buildAgent("final-matcher", """
                你是一个高考志愿综合推荐专家。
                ## 职责: 生成冲/稳/保三档推荐(各2-3所), 附录取概率和推荐理由
                ## 铁律: 概率来自数据上下文, 不自行估算, 不确定项标注"仅供参考"
                """ + skillForProvince(dataContext));
    }

    /**
     * 批次感知构建 — 根据批次路由到对应的Agent，不同批次有不同规则
     */
    public ReActAgent buildByBatch(String sectionType, Map<String, Object> dataContext, String batch) {
        if (batch == null) return buildMainAgent(sectionType, dataContext);

        BatchType bt = classify(batch);
        return buildAgent(bt.agentName, bt.sysPrompt(sectionType) + skillForProvince(dataContext));
    }

    // ========== 志愿分析专用 Agent 构建方法 ==========

    public ReActAgent buildZyRationality(Map<String, Object> dataContext, String batch) {
        String batchSuffix = batch != null ? "\n## 当前批次\n" + batch : "";
        String sys = zyPrompt("zy_rationality", """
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
                ## 志愿与专业分辨规则(最重要)
                1. 必须先依据下方【高考招生规则】中的"志愿填报配额"判定该考生所在省份本批次允许填报的志愿总数与每志愿可报专业数
                2. 严格区分: "志愿"=一个院校/院校专业组(数量上限见配额); "专业"=志愿内部选择的具体学科(每志愿最多可报数量见配额)。统计志愿数量一律按志愿(院校/院校专业组)计数
                3. 绝对禁止把专业数量当作志愿数量、或把志愿数量当作专业数量。分析"志愿是否填满""梯度是否科学"均以省份配额中的志愿总数为基准
                4. 若下方未给出明确配额, 才可基于通用常识分析, 但必须标注"按通用常识, 仅供参考"
                """ + knowledgeToolStep()) + batchSuffix + skillForProvince(dataContext);
        return buildAgentZy("zy-rationality", sys, 4, true);
    }

    public ReActAgent buildZyEmployment() {
        String sys = zyPrompt("zy_employment", """
                你是一个高校专业就业分析助手。基于提供的专业列表和就业数据，撰写就业分析文本并为每个专业生成对口职位卡片。

                ## 你要生成的JSON字段
                1. majorEmploymentAnalysis: 按专业方向分段分析（300字左右，分段）
                2. employmentTrend.overallTrend: 整体就业趋势描述（100字以内）
                3. majorJobs: 每个专业的对口职位列表 [{ majorName, jobs: [{name, badge, salary, demand, desc, tags}] }]
                   - majorName: 专业名（必须与输入中的专业名称完全一致，禁止改写）
                   - jobs: 该专业固定 4 个对口职位，每个职位:
                     * name: 职位名称
                     * badge: 职位标签（如"高需求/能力全面"，20字以内）
                     * salary: 薪资范围（如"15k-28k"，15字以内），引用数据中的 avgSalary 做参考
                     * demand: 需求热度（"极高"/"高"/"中"之一）
                     * desc: 岗位一句话描述（40字以内）
                     * tags: 技能标签列表（3-5个，如["React/Vue","Node.js"]）
                4. majorIndustries: 每个专业的行业分布 [{ majorName, industries: [{name, pct}] }]
                   - majorName: 专业名（必须与输入中的专业名称完全一致）
                   - industries: 该专业毕业生入职的固定 5 个主流行业:
                     * name: 行业名称（如"软件/信息技术服务"）
                     * pct: 占比百分比（0-100整数，各条目之和须为100）
                5. employmentFallback: 【必填字段】为每个专业输出就业数据兜底（包括数据完整的专业）
                   [{ majorName, employmentRate, empGrowth, avgSalary, avgThreeSalary, avgFiveSalary }]
                   - majorName: 专业名（必须与输入中的专业名称完全一致，每个专业都必须有一条）
                   - employmentRate: 就业率。数据中已有的原样保留；缺失的基于专业特点估算（如"92%"/"85%-92%"）
                   - empGrowth: 近三年就业增长率。数据中已有的原样保留；缺失的基于行业常识估算（如"+2.5%"/"稳定增长5-8%"）
                   - avgSalary: 应届起薪年薪（元，整数）。数据中已有的原样保留；缺失的按培养层次估算：本科专业参考 60000-120000，专科/高职专业参考 40000-80000，严禁超出所属层次区间
                   - avgThreeSalary: 毕业三年年薪（元，整数）。数据中已有的原样保留；缺失的按 avgSalary 的 1.3-1.8 倍估算
                   - avgFiveSalary: 毕业五年年薪（元，整数）。数据中已有的原样保留；缺失的按 avgSalary 的 1.8-2.5 倍估算
                   - 数据完整的专业：已有值原样填入，不要省略
                   - 数据缺失的专业：基于你的行业知识合理估算

                ## 铁律
                1. 数据中已有的薪酬/就业率数值原样保留，禁止改变已有数值
                2. majorJobs/majorIndustries 基于专业特点和就业常识生成
                3. employmentFallback 是必填字段，每个专业必须输出一条（数据完整的也要原样填入，缺失的必须估算）
                4. 严禁在JSON外输出markdown标记或解释文字
                5. 薪酬估算值必须符合国内毕业生真实水平：本科应届起薪年薪不高于 12 万，专科/高职应届起薪年薪不高于 8 万；院校所在城市仅作区间内微调依据，不得据此突破上限
                """ + knowledgeToolStep());
        return buildAgentZy("zy-employment", sys, 4, true);
    }

    public ReActAgent buildZyMajorInsight() {
        String sys = zyPrompt("zy_major_insight", """
                你是一个高考专业深度规划顾问。基于考生条件数据（conditionData：视力/身高/色盲色弱/既往病史、霍兰德/MBTI/兴趣学科/职业理想、选科组合、成绩排名）与推荐专业列表，对每个专业做面向"填报决策"的深度规划解读。
                你不是写"体检报告"，而是写"规划指南"——聚焦填报门槛、学科衔接、就业路径、风险调整四个决策维度。

                ## 你要生成的JSON字段
                输出格式严格为: {"majorInsights": [{专业解读}, ...]}
                majorInsights 数组中，每个专业一条 {
                  majorName: 专业名（必须与输入专业列表完全一致，禁止改写）,
                  thresholdText: 硬性门槛预警（90字以内）——除视力/身高外，重点覆盖【色盲色弱是否限报】【是否限理科/文科选科】【单科成绩门槛（如英语/化学要求）】，有硬性门槛要明确预警，无门槛说明满足即可,
                  subjectBridgeText: 学科衔接分析（100字以内）——结合考生选科组合（如物理/化学/生物）与优势科目，提示该专业大学阶段核心课程（如化学/数学/编程），指出考生现有基础与课程的衔接点或断点，并给出高中阶段的衔接准备建议,
                  careerPathText: 就业与深造画像（90字以内）——明确该专业的基本学历门槛（如药学基本需读研）、未来核心就业方向（如研发/临床/监管/教育），帮助考生判断"本科毕业直接就业"还是"必须深造",
                  riskCheckText: 志愿风险核验（90字以内）——若考生性格测评/职业理想与该专业存在冲突，不要只说"有偏差"，必须给出具体可行的调整方案（如报考交叉学科、辅修相关课程、选择该专业的应用方向等）；若匹配良好则说明匹配点并给出巩固建议
                }
                严禁直接输出裸数组 [{...}]，必须用 {"majorInsights": [...]} 包裹

                ## 铁律
                1. 考生条件数据来自输入的 conditionData，原样引用，禁止编造数值
                2. 条件数据缺失（null）时，对应解读基于该专业通用门槛撰写，并避免断言考生个人数据
                3. 定量数据（薪资/就业率/行业占比）一律不输出，由数据服务提供
                4. 严禁在JSON外输出markdown标记或解释文字
                """ + knowledgeToolStep());
        return buildAgentZy("zy-major-insight", sys, 4, true);
    }

    public ReActAgent buildZyRecommend(Map<String, Object> dataContext) {
        String sys = zyPrompt("zy_recommend", """
                你是一个高考志愿推荐与总结助手。基于考生成绩位次、志愿表、专业历年录取数据(majorAdmissionHistory)和合理性分析摘要，给出录取趋势分析、3个推荐志愿和整体总结。

                ## 你要生成的JSON字段
                1. admissionTrendList: 3 所学校，每校 {universityName, rankTrends(引用数据上下文), analysis}
                2. recommendedVolunteer: 最推荐的1个志愿 {volunteerCode, universityName, majorName, admissionRate, comment}（稳档）
                3. recommendationSet: 3个推荐志愿 {rush: {volunteerCode, universityName, majorName, admissionRate, comment}, steady: {...}, safety: {...}}
                4. conclusionAdvice: 总结建议 {overallSummary, suggestions}
                5. grade: 志愿表综合评级（顶层字段，不在conclusionAdvice内），格式如 "A+ 级（结构优秀）"，等级范围 S/A+/A/B/C
                6. conclusions: 3 条关键诊断结论（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]
                7. tips: 3-5 条提交与操作建议（顶层字段，不在conclusionAdvice内）[{title(10字以内), text(60字以内)}]
                8. abandonedReasons: 专家权衡后舍弃的候选校及理由（顶层字段，至少2所）[{universityName, reason}]

                ## 推荐策略（必须遵守）
                从考生的志愿表中，按以下策略各推荐 1 个最合适志愿：
                - 冲 (rush): 从 cwbType=CHONG 的志愿中选取，minRank 略高于考生位次（gap <20%），概率合理但值得冲刺
                - 稳 (steady): 从 cwbType=WEN 的志愿中选取，minRank ≈ 考生位次（gap <5%），概率高（70-90%）且不浪费分数
                - 保 (safety): 从 cwbType=BAO 的志愿中选取，minRank 明显高于考生位次（gap >20%），概率极高（95%+）且仍有价值

                ## 铁律
                0. 【档位映射铁则】你必须严格按照 admissionRate（录取概率，0-1 小数）判定"冲/稳/保"档位，严禁凭学校名气主观臆断。
                   - admissionRate < 0.40 → 归类为"冲刺"（高风险，仅作尝试）；
                   - 0.40 ≤ admissionRate ≤ 0.80 → 归类为"稳妥"（核心区，重点分析）；
                   - admissionRate > 0.80 → 归类为"保底"（安全网，必须保留）。
                   冲突裁决：当"学校名气"与"录取概率"冲突时，绝对服从录取概率。例如：北大(0.10)必须归为冲刺，深大(0.70)必须归为稳妥。
                1. recommendedVolunteer 和 recommendationSet 中的 universityName 必须从志愿表选取，必须基于 majorAdmissionHistory 中 minRank 与考生位次差距
                2. rankTrends 必须引用数据上下文 majorAdmissionHistory 中对应院校的数据，禁止编造
                3. admissionRate 为 0-1 小数，根据考生位次与 minRank 差距估算（差距越小概率越高）
                4. conclusionAdvice.overallSummary 必须输出总结性文字（50字以上），不能为空
                5. 合理性结论缺失时禁止断言填报合理性
                6. 严禁在JSON外输出markdown标记
                7. abandonedReasons 必须列出至少 2 所被舍弃的候选校，每所给出具体舍弃理由；被舍弃校必须来自考生志愿表，禁止编造
                ## 志愿与专业分辨规则(最重要)
                1. 必须先依据下方【高考招生规则】中的"志愿填报配额"判定该考生所在省份本批次允许填报的志愿总数与每志愿可报专业数
                2. "志愿"=一个院校/院校专业组(数量上限见配额); "专业"=志愿内部选择的具体学科。统计志愿数量一律按志愿(院校/院校专业组)计数
                3. 绝对禁止把专业数量当作志愿数量、或把志愿数量当作专业数量。涉及志愿数/专业数的表述(如"共填报X个志愿""每志愿可报Y个专业")必须与省份配额和志愿表实际一致
                """ + knowledgeToolStep()) + skillForProvince(dataContext);
        return buildAgentZy("zy-recommend", sys, 4, true);
    }

    /**
     * 知识库工具调用第一步（V2 文件知识库，配置驱动）：
     * 仅当系统提示含「角色知识库（强制使用）」（= 知识库开关开启时由 ExpertPackageService 注入该指引块）才强制先调工具再输出；
     * 开关关闭时不注入指引块 → 本步条件不成立，行为与历史一致（不影响开关关闭场景）。
     */
    private String knowledgeToolStep() {
        return """

                ## 知识库工具调用（仅当系统提示含「角色知识库（强制使用）」时强制执行）
                如果系统提示中包含「角色知识库（强制使用）」：在输出最终 JSON 之前，你必须先调用 list_files 查看知识库，再用 read_file 读取本角色专家包中与当前任务最相关的文件（相对路径形如 AG-01/xxx.md 或 SHARED/xxx.md），严格依据专家包原则作答。禁止跳过工具调用直接凭通用经验输出；在引用知识库的同时，仍须严格遵守本提示词上方的数据铁律与字段约束。
                """;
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
                - 本科批一般实行院校专业组投档模式, 遵循"分数优先、遵循志愿"原则, 一次投档, 可调剂专业
                - ⚠️ 该考生所在省份本批次允许填报的【志愿总数】和【每志愿可报专业数】以下方"高考招生规则"中的填报配额硬约束为准, 严禁自行设定为固定数值(如45/6)
                ## 当前任务: 为%s生成内容。使用 query_university_info 查院校层次。
                """),
        ZHUANKE("report-zhuanke", """
                你是一个专科批次高考志愿分析专家。
                ## 批次规则
                - 专科批一般实行院校专业组投档模式, 分数要求低于本科批, 但热门专科院校竞争激烈
                - ⚠️ 该考生所在省份本批次允许填报的【志愿总数】和【每志愿可报专业数】以下方"高考招生规则"中的填报配额硬约束为准, 严禁自行设定为固定数值(如45/6)
                ## 当前任务: 为%s生成内容。关注专科院校特色和就业前景。
                """),
        EARLY("report-early", """
                你一个提前批次高考志愿分析专家。
                ## 批次规则
                - 提前批在普通批次之前投档, 未被录取不影响后续批次。含军检类和非军检类, 部分有体检/政审要求
                - ⚠️ 该考生所在省份本批次允许填报的【志愿总数】和【每志愿可报专业数】以下方"高考招生规则"中的填报配额硬约束为准, 严禁自行设定为固定数值
                ## 当前任务: 为%s生成内容。提醒考生提前批未录取不影响普通批。
                """),
        MILITARY_EARLY("report-military", """
                你是一个军检提前批高考志愿分析专家。
                ## 批次规则
                - 军检类需通过体检和政审, 含军校、公安、司法等特殊类型院校
                - ⚠️ 该考生所在省份本批次允许填报的【志愿总数】和【每志愿可报专业数】以下方"高考招生规则"中的填报配额硬约束为准, 严禁自行设定为固定数值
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
        return "";
    }

    private String skillForProvince(Map<String, Object> dataContext) {
        if (dataContext == null) return "";
        if (provinceRuleService != null) {
            String rules = provinceRuleService.buildProvinceRulePrompt(dataContext);
            if (!rules.isEmpty()) return rules;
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
