package com.fkw.reportengine.appscope.orchestrator;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import com.fkw.reportengine.appscope.agent.ExpertPackageService;
import com.fkw.reportengine.appscope.builder.ReportAgentBuilder;
import com.fkw.reportengine.appscope.core.AgentScopeConfig;
import com.fkw.reportengine.client.DataAssetClient;
import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import com.fkw.reportengine.appscope.output.ZyRationalityOutput;
import com.fkw.reportengine.appscope.output.ZyEmploymentOutput;
import com.fkw.reportengine.appscope.output.ZyMajorInsightOutput;
import com.fkw.reportengine.appscope.output.ZyRecommendOutput;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.github.haibiiin.json.repair.JSONRepair;
import io.github.haibiiin.json.repair.JSONRepairConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.Semaphore;

/**
 * 志愿分析报告三Agent编排器
 *
 * 时序: 1(合理性) -> 3(推荐)      2(就业, 独立并行)
 * 降级: 每组独立 45s 超时 -> onErrorResume(fallbackMarker)
 * 等级: L1=1, L2=1+3, L3=1+2+3
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
public class ZyDiagnosisOrchestrator {

    private final ReportAgentBuilder agentBuilder;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private static final Duration AGENT_TIMEOUT = Duration.ofSeconds(45);
    /** majorInsight 重试预算（ms）：首轮失败后仅当未超此预算才重试，防止并行阶段拖爆外层 180s AI 预算 */
    private static final long MAJOR_INSIGHT_RETRY_BUDGET_MS = 20_000L;
    private static final String FALLBACK_RATIONALITY = "志愿合理性分析暂不可用。";
    private static final String FALLBACK_EMPLOYMENT  = "就业市场分析暂不可用。";
    private static final String FALLBACK_RECOMMEND   = "录取趋势与总结暂不可用。";

    private final DataAssetClient dataAssetClient;

    /**
     * 志愿分析 AI 阶段的并发护栏：限制同一时刻进入 DeepSeek 的模型调用数。
     *
     * <p>背景：短时间连续（改省份/改选科后多次点击）并发生成多份报告时，每份报告会并行跑
     * a1/a2/a2b 三个 Agent、随后串行 a3，共 4 次独立 Agent 调用；两份报告并发即最多约 8 次
     * 同时打向同一个 DeepSeek 端点，端点被打满后单次调用延迟暴涨、超过 45s AGENT_TIMEOUT 又被重试，
     * 形成正反馈，整段 AI 阶段被拖向/超过外层 180s 预算，前端进度停在"生成中(60%)"不动 → 表现为
     * "卡住生成"。
     *
     * <p>用公平信号量把并发模型调用限制在 {@code agentscope.max-concurrency}（默认 6），
     * 让并发的多份报告排队、错峰调用而不是集体打爆端点；每个调用都接近其理想延迟（快），
     * AI 阶段整体反而更快收敛在预算内。轻载单份报告无竞争，行为与改动前完全一致。
     */
    private final Semaphore aiConcurrency;

    /** 专家知识底座（可选）：知识库开关开启时，给每个 zy agent 的用户消息前置"先调工具"指令（用户消息级指令模型遵循度最高，探针已验证） */
    @Autowired(required = false)
    private ExpertPackageService expertPackageService;

    public ZyDiagnosisOrchestrator(ReportAgentBuilder agentBuilder, DataAssetClient dataAssetClient) {
        this(agentBuilder, dataAssetClient, null);
    }

    @Autowired
    public ZyDiagnosisOrchestrator(ReportAgentBuilder agentBuilder, DataAssetClient dataAssetClient,
                                   AgentScopeConfig config) {
        this.agentBuilder = agentBuilder;
        this.dataAssetClient = dataAssetClient;
        int permits = (config != null && config.getMaxConcurrency() > 0)
                ? config.getMaxConcurrency() : 6;
        this.aiConcurrency = new Semaphore(permits, true);
        log.info("[ZyDiagnosis] AI 并发护栏: maxConcurrency={}", permits);
    }

    /**
     * @return 序列化后的完整 ai map JSON 字符串 (含 meta + fallback + 12字段)
     */
    public Mono<String> analyze(String taskId, Long userId, Long studentId, int level,
                                 Map<String, Object> dataContext, String province, String batch) {
        return analyze(taskId, userId, studentId, level, dataContext, province, batch, null);
    }

    /**
     * 志愿分析报告编排入口（可携带 AI 阶段进度回调）。
     *
     * <p>{@code progress} 非空时，在 a1/a2/a2b/a3 各 Agent 完成时回调目标百分比，
     * 供上层细分 AI 阶段进度——避免并行 AI 期间前端长时间停在"生成中(60%)"不动（"卡住生成"体感）。
     * 百分比区间约定与本编排器外层阶段一致：60=AI 开始，65/72/78/80 = a1/a2/a2b/a3 完成，结束回到外层 80。
     */
    public Mono<String> analyze(String taskId, Long userId, Long studentId, int level,
                                 Map<String, Object> dataContext, String province, String batch,
                                 java.util.function.Consumer<Integer> progress) {
        log.info("[ZyDiagnosis] 开始分析: taskId={}, userId={}, studentId={}, level={}", taskId, userId, studentId, level);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> aspList;
        // 取数优先级：aspirationList.aspirations（真志愿表，志愿组级）→ 顶层 aspirations（兼容旧调用/单测）
        // → majorHistory.majors（兜底）。线上 E1 恒无顶层 aspirations，原先直接落到 majorHistory
        // （专业展开扁平列表、无 majorGroupCode/enrollmentCode）→ 同一院校多组被合并、无录取史组整组缺失，
        // AI 统计的志愿数与省份配额/小程序志愿表（aspirationList 口径）冲突。
        Object raw = null;
        Object al = dataContext.get("aspirationList");
        if (al instanceof Map) {
            raw = ((Map<String, Object>) al).get("aspirations");
        }
        if (raw == null || (raw instanceof List && ((List<?>) raw).isEmpty())) {
            raw = dataContext.get("aspirations");
        }
        if (raw == null || (raw instanceof List && ((List<?>) raw).isEmpty())) {
            Object mh = dataContext.get("majorHistory");
            if (mh instanceof Map) {
                raw = ((Map<String, Object>) mh).get("majors");
            }
        }
        if (raw instanceof List) {
            aspList = (List<Map<String, Object>>) raw;
        } else {
            aspList = Collections.emptyList();
        }
        if (aspList.isEmpty()) {
            return Mono.error(new ApiException(
                    ErrorCode.ASPIRATION_EMPTY.getCode(), "志愿表为空，请先填报志愿再生成分析报告"));
        }

        Map<String, Object> ai = new java.util.concurrent.ConcurrentHashMap<>();
        Map<String, String> meta = new java.util.concurrent.ConcurrentHashMap<>();
        Map<String, String> fallback = new java.util.concurrent.ConcurrentHashMap<>();

        // 数据服务推荐志愿前置——AI 不应改写
        Object dsRecommend = dataContext.get("recommendMajors");
        if (dsRecommend != null) {
            ai.put("recommendMajorsRaw", dsRecommend);
        }

        // 会话隔离：以每次生成唯一的 taskId 作为 AgentScope 记忆命名空间，避免同一 userId 连续生成多份报告时
        // 会话记忆被复用/串数据（表现为报告内容错乱）。taskId 缺失时回退 studentId+毫秒，保持兼容。
        String sessionPrefix = "zy_" + (taskId != null ? taskId : (studentId + "_" + System.currentTimeMillis())) + "_";
        final String sessionUser = taskId != null ? taskId : String.valueOf(userId);

        boolean needRationality = true;   // Agent 1: 始终执行
        boolean needRecommend   = true;   // Agent 3: 始终执行
        boolean needEmployment  = true;   // Agent 2: 始终执行

        // 数据竞争修复：并行阶段(a1/a2/a2b)对共享 dataContext 只读。a2(就业)原本在并行线程里直接
        // mutate dataContext.recommendMajors.majors，而 a2b(专业解读)同时读取同一批 major(非线程安全
        // HashMap/LinkedHashMap)，短时间并发多份报告时读写相撞 → 报告内容错乱。改为把 AI 就业结果暂存到
        // per-invocation holder，并行结束后单线程合并写入(见下方 applyEmploymentEnrichment)。
        final EmploymentEnrichment employmentEnrichment = new EmploymentEnrichment();

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a1 = Mono.fromRunnable(() -> {
            if (!needRationality) { meta.put("rationality", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyRationality(dataContext, batch);
                String prompt = buildRationalityPrompt(dataContext, aspList);
                Msg result = invokeAgent(agent, prompt, sessionUser, sessionPrefix + "r1");
                ZyRationalityOutput out = parseOutput(result, ZyRationalityOutput.class);
                ai.put("overallEvaluation", escapeXml(out.overallEvaluation()));
                Object rawRc = out.rationalityCheck();
                log.info("[ZyDiagnosis] rationalityCheck raw type={}, value={}", 
                    rawRc != null ? rawRc.getClass().getSimpleName() : "null",
                    rawRc instanceof Map ? ((Map<?,?>)rawRc).keySet() : rawRc);
                ai.put("rationalityCheck", toMap(rawRc));
                ai.put("batchInfo", toMap(out.batchInfo()));
                ai.put("scoreRankAnalysis", toMap(out.scoreRankAnalysis()));
                meta.put("rationality", "OK");
                log.info("[ZyDiagnosis] 1合理性诊断完成");
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 1合理性诊断降级: {}", e.getMessage(), e);
                meta.put("rationality", "FALLBACK");
                fallback.put("rationality", FALLBACK_RATIONALITY);
            }
        }).doOnSuccess(v -> reportProgress(progress, 65))
          .subscribeOn(Schedulers.boundedElastic());

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a2 = Mono.fromRunnable(() -> {
            if (!needEmployment) { meta.put("employment", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyEmployment();
                String prompt = buildEmploymentPrompt(dataContext);
                Msg result = invokeAgent(agent, prompt, sessionUser, sessionPrefix + "e2");
                ZyEmploymentOutput out = parseOutput(result, ZyEmploymentOutput.class);
                log.info("[ZyDiagnosis] employmentFallback aiOutput: {}",
                    out.employmentFallback() != null ? out.employmentFallback() : "null");
                ai.put("majorEmploymentAnalysis", escapeXml(out.majorEmploymentAnalysis()));
                ai.put("employmentTrend", out.employmentTrend());
                // 并行阶段只读 dataContext：AI 就业结果暂存 holder，待 a1/a2/a2b 全部完成后单线程合并
                if (out.majorJobs() != null || out.majorIndustries() != null) {
                    employmentEnrichment.majorJobs = out.majorJobs();
                    employmentEnrichment.majorIndustries = out.majorIndustries();
                }
                // 兜底：数据服务未提供就业率时，用 AI 估算值填充（同样延后到并行结束再写）
                if (out.employmentFallback() != null && !out.employmentFallback().isEmpty()) {
                    employmentEnrichment.employmentFallback = out.employmentFallback();
                }
                meta.put("employment", "OK");
                log.info("[ZyDiagnosis] 2就业市场完成");
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 2就业市场降级: {}", e.getMessage(), e);
                meta.put("employment", "FALLBACK");
                fallback.put("employment", FALLBACK_EMPLOYMENT);
            }
        }).doOnSuccess(v -> reportProgress(progress, 72))
          .subscribeOn(Schedulers.boundedElastic());

        // ---- Agent 2b: 专业深度解读（独立并行，失败不影响其他组） ----
        // 以数据服务 recommendMajors.majors 为渲染基准，逐专业产出 insight：
        //   AI 命中 → 用 AI 内容；未命中/整体失败 → 通用兜底（保证卡片5 有专业就有内容，不再显示"暂未生成"）。
        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a2b = Mono.fromRunnable(() -> {
            try {
                ReActAgent agent = agentBuilder.buildZyMajorInsight();
                InsightEnsured ensured = null;
                List<String> lastError = new ArrayList<>();
                List<Map<String, Object>> aiInsights = new ArrayList<>();
                // 生产问题(卡片5专业解读降级)：模型输出超长(实测19872字符/3专业)被截断或JSON括号失衡 →
                // 解析失败 → 全 fallback。此处最多重试 1 次，用"精简+JSON完整性"反馈重出
                // （重试在精简指令下通常产出短输出，延迟可控；并行阶段仍在编排器预算内）。
                long mStart = System.currentTimeMillis();
                for (int attempt = 1; attempt <= 2; attempt++) {
                    String prompt = buildMajorInsightPrompt(dataContext);
                    if (!lastError.isEmpty()) {
                        prompt = prompt + "\n## 上次专业解读解析失败(本次必须修正)\n"
                                + String.join("; ", lastError)
                                + "\n请严格精简：thresholdText/subjectBridgeText/careerPathText/riskCheckText 各字段 ≤90~100字，"
                                + "输出简短合法的 {\"majorInsights\":[...]}，确保括号闭合、字段完整，严禁超长或截断。\n";
                    }
                    Msg result = invokeAgent(agent, prompt, sessionUser, sessionPrefix + "m2");
                    ZyMajorInsightOutput out = parseMajorInsight(result);
                    aiInsights.clear();
                    if (out.majorInsights() != null) {
                        for (ZyMajorInsightOutput.MajorInsight mi : out.majorInsights()) {
                            // 过滤：4 维度至少一项有内容才保留（防空板块伪装 OK）
                            if (hasAnyInsightText(mi)) {
                                aiInsights.add(buildInsightMap(mi.majorName(), mi));
                            }
                        }
                    }
                    InsightEnsured tmp = ensureMajorInsights(dataContext, aiInsights);
                    if (tmp.insights().isEmpty() || tmp.matched() == 0) {
                        lastError.add(tmp.insights().isEmpty()
                                ? "解析后无有效专业解读(输出可能过长/JSON非法)"
                                : "全部专业未命中 AI 解读(输出无效)，需精简重出");
                        // 预算护栏：首轮(含内部重试)已超时预算则不再重试，防止并行阶段拖爆外层 180s AI 预算
                        if (System.currentTimeMillis() - mStart > MAJOR_INSIGHT_RETRY_BUDGET_MS) {
                            break;
                        }
                        continue;
                    }
                    ensured = tmp;
                    break;
                }
                if (ensured == null) {
                    throw new IllegalStateException("专业解读解析失败(重试已尽力): " + String.join("; ", lastError));
                }
                ai.put("majorInsights", ensured.insights());
                // 审计：存在兜底即记 FALLBACK（majorInsights 仍完整渲染，meta 与渲染数据分离）
                meta.put("majorInsight", ensured.fallback() > 0 ? "FALLBACK" : "OK");
                log.info("[ZyDiagnosis] 2b专业解读完成: dataMajors={}, aiResults={}, matched={}, fallback={}, ignored={}",
                        ensured.matched() + ensured.fallback(), aiInsights.size(),
                        ensured.matched(), ensured.fallback(), ensured.ignored());
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 2b专业解读降级(重试已尽力): {}", e.getMessage(), e);
                // 整体失败/超时/解析失败：为所有数据专业写入通用兜底，保证卡片5 不空
                InsightEnsured ensured = ensureMajorInsights(dataContext, Collections.emptyList());
                if (!ensured.insights().isEmpty()) {
                    ai.put("majorInsights", ensured.insights());
                }
                meta.put("majorInsight", "FALLBACK");
            }
        }).doOnSuccess(v -> reportProgress(progress, 78))
          .subscribeOn(Schedulers.boundedElastic());

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a3 = Mono.fromRunnable(() -> {
            if (!needRecommend) { meta.put("recommend", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyRecommend(dataContext);
                ZyRecommendOutput out = null;
                List<String> lastFatal = new ArrayList<>();
                // V0 第三刀（方案2修订）：仅「防编造类致命错误」触发重试（最多2次）；
                // 展示增强类问题（abandonedReasons/档位口径）降为警告，不再整组降级。
                for (int attempt = 1; attempt <= 2; attempt++) {
                    String prompt = buildRecommendPrompt(dataContext, aspList, ai, meta);
                    // 重试反馈：把上次致命校验原因喂回 prompt，避免模型重复引用志愿表外院校
                    if (!lastFatal.isEmpty()) {
                        prompt = prompt + "\n## 上次推荐校验失败(本次必须修正)\n"
                                + String.join("; ", lastFatal)
                                + "\n请仅从【志愿表(全量)】中选取冲/稳/保推荐院校，严禁引用志愿表之外的院校。\n";
                    }
                    Msg result = invokeAgent(agent, prompt, sessionUser, sessionPrefix + "r3");
                    out = parseOutput(result, ZyRecommendOutput.class);
                    lastFatal = validateRecommendFatal(out, aspList);
                    if (lastFatal.isEmpty()) {
                        // 放行后记展示增强类警告（不重试）
                        List<String> warns = validateRecommendWarn(out, aspList);
                        if (!warns.isEmpty()) {
                            log.warn("[ZyDiagnosis] 3推荐展示增强警告(放行): {}", String.join("; ", warns));
                        }
                        break;
                    }
                    log.warn("[ZyDiagnosis] 3推荐校验未通过(致命/防编造)，第{}次重试: {}", attempt, String.join("; ", lastFatal));
                    out = null;
                }
                if (out == null || !lastFatal.isEmpty()) {
                    throw new IllegalStateException("推荐校验未通过(致命): " + String.join("; ", lastFatal));
                }

                // admissionTrendList: 独立产出
                ai.put("admissionTrendList", out.admissionTrendList() != null
                        ? out.admissionTrendList() : java.util.Collections.emptyList());

                // recommendedVolunteer: 已过校验（必在志愿表），直接落
                ZyRecommendOutput.RecommendedVolunteer rv = out.recommendedVolunteer();
                ai.put("recommendedVolunteer", rv != null
                        ? toVolunteerMap(rv) : java.util.Collections.emptyMap());

                // recommendationSet: 已过防编造校验，合法保留（档位口径警告不阻塞）
                Map<String, Object> recSet = new LinkedHashMap<>();
                if (out.recommendationSet() != null) {
                    if (out.recommendationSet().rush() != null) recSet.put("rush", toVolunteerMap(out.recommendationSet().rush()));
                    if (out.recommendationSet().steady() != null) recSet.put("steady", toVolunteerMap(out.recommendationSet().steady()));
                    if (out.recommendationSet().safety() != null) recSet.put("safety", toVolunteerMap(out.recommendationSet().safety()));
                }
                if (!recSet.isEmpty()) {
                    ai.put("recommendationSet", recSet);
                }

                // V0 第三刀：专家取舍理由渲染到报告（E1 模板 10.5 节读取 ai.abandonedReasons；
                // 不合规条目跳过渲染，但不整组降级）
                ai.put("abandonedReasons", toAbandonedList(out.abandonedReasons(), aspList, out));

                // conclusionAdvice: 有实质总结才写入（防空卡片伪装 OK）
                boolean hasConclusion = false;
                ZyRecommendOutput.ConclusionAdvice ca = out.conclusionAdvice();
                if (ca != null && ca.overallSummary() != null && !ca.overallSummary().isBlank()) {
                    Map<String, Object> caMap = new LinkedHashMap<>();
                    caMap.put("overallSummary", escapeXml(ca.overallSummary()));
                    caMap.put("suggestions", ca.getSuggestionsText());
                    if (out.grade() != null && !out.grade().isBlank()) caMap.put("grade", escapeXml(out.grade()));
                    if (out.conclusions() != null && !out.conclusions().isEmpty()) caMap.put("conclusions", out.conclusions());
                    if (out.tips() != null && !out.tips().isEmpty()) caMap.put("tips", out.tips());
                    ai.put("conclusionAdvice", caMap);
                    hasConclusion = true;
                }

                // 统一判定：有任意实质产出才 OK，否则 FALLBACK（走 fallback-card，不渲染空卡片）
                boolean hasAny = hasConclusion || !recSet.isEmpty() || rv != null
                        || (out.admissionTrendList() != null && !out.admissionTrendList().isEmpty());
                if (!hasAny) {
                    throw new IllegalStateException("推荐总结无实质产出(空/字段全空)");
                }
                meta.put("recommend", "OK");
                log.info("[ZyDiagnosis] 3推荐总结完成");
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 3推荐总结降级: {}", e.getMessage(), e);
                meta.put("recommend", "FALLBACK");
                fallback.put("recommend", FALLBACK_RECOMMEND);
                ai.remove("admissionTrendList");
                ai.remove("recommendedVolunteer");
                ai.remove("recommendationSet");
                ai.remove("abandonedReasons");
                ai.remove("conclusionAdvice");
            }
        }).doOnSuccess(v -> reportProgress(progress, 80))
          .subscribeOn(Schedulers.boundedElastic());

        // 预先从数据服务补齐省份高考规则（志愿总数/每志愿专业数配额），落实"先查考生所在地区规则，再据此分辨志愿数与专业数"
        Mono<Void> ensureRule = Mono.<Void>fromRunnable(() -> ensureProvinceRule(dataContext, province, batch))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(e -> {
                    log.warn("[ZyDiagnosis] 预查省份规则失败，降级为空(走通用常识): {}", e.getMessage());
                    return Mono.<Void>empty();
                });

        return ensureRule
                .then(Mono.when(a1, a2, a2b))
                // 并行段全部结束后，单线程把 a2 暂存的 AI 就业结果合并进 dataContext，再跑 a3/收尾。
                // 此时无并发读者，injectMajorEnrichment/injectEmploymentFallback 的写入是线程安全的。
                .then(Mono.<Void>fromRunnable(() -> applyEmploymentEnrichment(dataContext, employmentEnrichment)))
                .then(a3)
                .then(Mono.fromCallable(() -> buildFinalAiMap(dataContext, ai, meta, fallback)));
    }

    /**
     * 预先补齐考生所在省份的高考招生规则（志愿总数/每志愿专业数配额）。
     *
     * <p>根因：志愿分析报告把"志愿"和"专业"弄混，是因为 AI 拿不到该省"可填报志愿数/每志愿专业数"——
     * student.provinceRule 从未被填充（OrchestratorRegistry/GaokaoOrchestrator 是未接线代码，
     * /api/da/province-rules 专用接口在数据服务上不存在）。
     *
     * <p>省份规则的权威来源（数据服务接口文档 api-doc-数据服务接口(execute-query).md）：
     * {@code POST /api/da/execute-query} + {@code dataView=strategy_guide, params={gkInfoId}}，
     * 返回 {@code provincialNote}（如"广东实行院校专业组填报模式，最多可填报45个志愿，每个志愿最多可选6个专业"）。
     *
     * <p>本方法：
     * <ol>
     *   <li>幂等：student.provinceRule 已存在则直接返回；</li>
     *   <li>优先从 dataContext.strategyGuide.provincialNote 提取（模板数据源已配 REMOTE strategy_guide 时复用）；</li>
     *   <li>否则用 dataContext.gkInfoId 调数据服务 strategy_guide 数据视图获取 provincialNote；</li>
     *   <li>从 provincialNote 解析志愿数/专业数，连同原文写入 student.provinceRule，
     *       使 ProvinceRuleService 的配额硬约束与 AI prompt 真正生效：先查地区规则，再据此分辨志愿数与专业数。</li>
     * </ol>
     * 全程降级不阻断：任何失败仅记 warn，报告继续按通用常识生成。
     */
    @SuppressWarnings("unchecked")
    private void ensureProvinceRule(Map<String, Object> dataContext, String province, String batch) {
        if (dataContext == null) return;
        Object studentObj = dataContext.get("student");
        Map<String, Object> student = (studentObj instanceof Map)
                ? (Map<String, Object>) studentObj : new LinkedHashMap<>();
        if (!((Map<?, ?>) student).isEmpty()) {
            Object existing = student.get("provinceRule");
            if (existing instanceof Map && !((Map<?, ?>) existing).isEmpty()) {
                return; // 已有规则，无需重复处理（幂等）
            }
        }

        // 1) 优先复用 dataContext 中已有的 strategyGuide.provincialNote（模板数据源已配 REMOTE strategy_guide 时）
        String note = extractStrategyNote(dataContext.get("strategyGuide"));

        // 2) 没有则调数据服务 strategy_guide 数据视图（需要 gkInfoId，baseContext 已放入 dataContext）
        if (note == null || note.isBlank() || note.contains("暂无")) {
            Object gkInfoId = dataContext.get("gkInfoId");
            if (gkInfoId != null) {
                try {
                    Map<String, Object> guide = dataAssetClient
                            .executeRemoteQuery("strategy_guide", Map.of("gkInfoId", gkInfoId))
                            .block(java.time.Duration.ofSeconds(10));
                    String remote = extractStrategyNote(guide);
                    if (remote != null && !remote.isBlank() && !remote.contains("暂无")) {
                        note = remote;
                    }
                } catch (Exception e) {
                    log.warn("[ZyDiagnosis] 查询省份规则(strategy_guide)失败(降级为空): gkInfoId={}, error={}",
                            gkInfoId, e.getMessage());
                }
            } else {
                log.warn("[ZyDiagnosis] dataContext 缺少 gkInfoId，无法查询省份规则");
            }
        }

        if (note == null || note.isBlank()) {
            log.warn("[ZyDiagnosis] 未获取到省份规则文案: province={}", province);
            return;
        }

        // 3) 从 provincialNote 解析志愿数/专业数配额，连同原文写入 student.provinceRule
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("note", note);
        if (batch != null && !batch.isBlank()) {
            rule.put("batch", batch);
        }
        java.util.regex.Matcher mv = VOLUNTEER_PATTERN.matcher(note);
        if (mv.find()) {
            rule.put("aspirationNum", Integer.valueOf(mv.group(1)));
        }
        java.util.regex.Matcher mm = MAJOR_PATTERN.matcher(note);
        if (!mm.find()) {
            mm = MAJOR_FALLBACK_PATTERN.matcher(note); // 兜底：仅"X个专业"（不会与"X个志愿"冲突）
        }
        if (mm.find()) {
            rule.put("majorNum", Integer.valueOf(mm.group(1)));
        }
        java.util.regex.Matcher gk = MODE_PATTERN.matcher(note);
        if (gk.find()) {
            rule.put("admissionMode", gk.group(1));
        }
        student.put("provinceRule", rule);
        dataContext.put("student", student);
        log.info("[ZyDiagnosis] 已补齐省份规则: province={}, aspirationNum={}, majorNum={}, note={}",
                province, rule.get("aspirationNum"), rule.get("majorNum"), note);
    }

    /** provincialNote 中的"X个志愿" */
    private static final java.util.regex.Pattern VOLUNTEER_PATTERN =
            java.util.regex.Pattern.compile("(\\d+)\\s*个志愿");
    /** provincialNote 中的"每志愿最多X个专业" */
    private static final java.util.regex.Pattern MAJOR_PATTERN =
            java.util.regex.Pattern.compile("每个?志愿[^\\d]{0,8}(\\d+)\\s*个专业");
    /** 兜底：provincialNote 中的"X个专业" */
    private static final java.util.regex.Pattern MAJOR_FALLBACK_PATTERN =
            java.util.regex.Pattern.compile("(\\d+)\\s*个专业");
    /** provincialNote 中的填报模式（院校专业组/专业平行等） */
    private static final java.util.regex.Pattern MODE_PATTERN =
            java.util.regex.Pattern.compile("实行[\"“]?([^\"”，。]{2,12})[\"”]?填报模式");

    /**
     * 从 strategy_guide 数据视图的返回结构中提取 provincialNote。
     * dataContext.strategyGuide 或 executeRemoteQuery 返回的 Map 均为 {principles, commonErrors, provincialNote}。
     */
    private String extractStrategyNote(Object strategyGuideObj) {
        if (!(strategyGuideObj instanceof Map<?, ?> guide)) return null;
        Object note = guide.get("provincialNote");
        return note != null ? note.toString() : null;
    }

    /** 知识库开关开启时，前置到 zy agent 用户消息的"先调工具"指令（用户消息级指令，模型遵循度最高） */
    private static final String KNOWLEDGE_STEP_PROMPT =
            "【知识库要求（必须执行）】\n"
            + "在生成最终 JSON 之前，你必须先调用 list_files 查看知识库中可用的知识文件，"
            + "再用 read_file 读取本角色专家包中与当前任务最相关的文件（相对路径形如 AG-01/xxx.md 或 SHARED/xxx.md），"
            + "严格依据专家包原则作答后再输出。禁止跳过工具调用直接凭通用经验输出。\n\n";

    /** 知识库开关开启时给用户消息前置工具调用指令；关闭时原样返回（不影响开关关闭场景）。 */
    private String maybePrependKnowledgeStep(String prompt) {
        if (expertPackageService != null && expertPackageService.isInjectEnabled()) {
            return KNOWLEDGE_STEP_PROMPT + prompt;
        }
        return prompt;
    }

    /**
     * 调用 Agent 并自动重试。
     *
     * @param sessionUser AgentScope 会话记忆维度（userId 位）：调用方传入的是按 taskId 隔离后的
     *                    sessionUser（见 analyze 内定义），而非系统 userId —— 保证同一用户连续生成
     *                    多份报告时会话记忆互不串用，避免报告内容错乱。
     * @param sessionId   会话 ID（已含 taskId 前缀，每次生成唯一）
     */
    private Msg invokeAgent(ReActAgent agent, String prompt, String sessionUser, String sessionId) {
        String userContent = maybePrependKnowledgeStep(prompt);
        // LLM 偶发失败（超时/网络抖动/限流）自动重试 1 次，降低单点故障导致的降级概率
        for (int attempt = 1; attempt <= 2; attempt++) {
            // 并发护栏：公平地获取一个 DeepSeek 调用许可，防止并发的多份报告把端点打满后
            // 相互拖慢（→ AI 阶段超时"卡住生成"）。等待超过 AGENT_TIMEOUT 还未轮到时，
            // 放弃本次尝试走重试/降级，避免排队把外层 AI 阶段 180s 预算拖爆。
            try {
                if (!aiConcurrency.tryAcquire(AGENT_TIMEOUT.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    log.warn("[ZyDiagnosis] AI 并发许可等待超时，放弃本次尝试: sessionId={}, attempt={}", sessionId, attempt);
                    continue;
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                log.warn("[ZyDiagnosis] AI 并发许可获取被中断: sessionId={}, attempt={}", sessionId, attempt);
                return null;
            }
            try {
                final int curAttempt = attempt;
                Msg result = agent.call(List.of(new UserMessage(userContent)),
                        RuntimeContextFactory.create(sessionUser, sessionId + "_a" + attempt))
                    .timeout(AGENT_TIMEOUT)
                    .onErrorResume(e -> {
                        log.warn("[ZyDiagnosis] Agent调用超时/失败: sessionId={}, attempt={}, error={}",
                            sessionId, curAttempt, e.getMessage());
                        return null;
                    })
                    .block();
                if (result != null && result.getTextContent() != null
                        && !result.getTextContent().isBlank()) {
                    return result;
                }
                log.warn("[ZyDiagnosis] Agent返回空结果: sessionId={}, attempt={}", sessionId, attempt);
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] Agent调用异常: sessionId={}, attempt={}, error={}",
                    sessionId, attempt, e.getMessage(), e);
            } finally {
                aiConcurrency.release();
            }
        }
        return null;
    }

    /**
     * AI 阶段进度回调（空回调为空操作）。由各 Agent 完成时触发，供外层细分"生成中"进度，
     * 避免 AI 并行期间前端长期停在固定百分比不动（"卡住生成"体感）。
     */
    private static void reportProgress(java.util.function.Consumer<Integer> progress, int pct) {
        if (progress != null) {
            progress.accept(pct);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T parseOutput(Msg result, Class<T> clazz) throws Exception {
        if (result == null || result.getTextContent() == null) {
            throw new RuntimeException("Agent返回空");
        }
        String raw = result.getTextContent().trim();
        log.info("[ZyDiagnosis] Agent原始输出: {}",
            raw.length() > 500 ? raw.substring(0, 500) + "...(len=" + raw.length() + ")" : raw);
        return parseOutputText(raw, clazz);
    }

    /**
     * 专业解读解析（容错裸数组）：模型偶发未按 {@code {"majorInsights":[...]}} 包裹而直接返回裸数组 {@code [{...}]}，
     * 导致反序列化失败 → 卡片5 内容缺失。此处自动包裹后再走标准解析链。
     */
    private ZyMajorInsightOutput parseMajorInsight(Msg result) throws Exception {
        if (result == null || result.getTextContent() == null) {
            throw new RuntimeException("Agent返回空");
        }
        String raw = result.getTextContent().trim();
        log.info("[ZyDiagnosis] Agent原始输出: {}",
            raw.length() > 500 ? raw.substring(0, 500) + "...(len=" + raw.length() + ")" : raw);
        // 去 markdown 代码围栏（```json ... ```）后若为裸数组则包裹
        if (raw.startsWith("```")) {
            raw = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "").trim();
        }
        if (raw.startsWith("[")) {
            raw = "{\"majorInsights\":" + raw + "}";
            log.info("[ZyDiagnosis] 专业解读裸数组已自动包裹为 majorInsights");
        }
        return parseOutputText(raw, ZyMajorInsightOutput.class);
    }

    @SuppressWarnings("unchecked")
    private <T> T parseOutputText(String raw, Class<T> clazz) throws Exception {
        // 剥 markdown 代码围栏（```json ... ```）：模型偶发以代码块包裹 JSON，直接解析必然失败
        // （反引号不是合法 JSON 字符）。与 parseMajorInsight 的容错一致，通用入口同样处理。
        if (raw.startsWith("```")) {
            raw = raw.replaceAll("^```(?:json)?\\s*", "").replaceAll("\\s*```$", "").trim();
        }
        // 优先直接解析（LLM 正常输出通常就是合法 JSON，避免额外处理引入问题）
        try {
            return objectMapper.readValue(raw, clazz);
        } catch (Exception directEx) {
            log.debug("[ZyDiagnosis] 直接解析失败({}), 尝试 json-repair: {}",
                clazz.getSimpleName(), directEx.getMessage());
        }
        // 直接解析失败 → 使用 json-repair 自动修复 LLM 生成的异常 JSON
        // （markdown包裹/裸换行/非法转义/缺引号等）。修复本身可能偶发异常，须隔离防护。
        String repaired;
        try {
            JSONRepairConfig config = new JSONRepairConfig();
            config.enableExtractJSON();
            repaired = new JSONRepair(config).handle(raw);
        } catch (Exception repairEx) {
            // json-repair 偶发崩溃(输入含特殊字符等)时，保留原始文本供后续兜底
            log.warn("[ZyDiagnosis] json-repair 处理异常({}), 使用原始文本: {}",
                repairEx.getMessage(), repairEx);
            repaired = raw;
        }
        try {
            return objectMapper.readValue(repaired, clazz);
        } catch (Exception e) {
            log.warn("[ZyDiagnosis] JSON修复后仍解析失败({}), 使用空fallback: {}",
                clazz.getSimpleName(), e.getMessage());
            return objectMapper.readValue("{}", clazz);
        }
    }

    /**
     * 推荐志愿是否在考生志愿表中（universityName 匹配 universityName 或 collegeName）。
     * <p>V0 第三刀：不再"静默丢弃"——不合规由 {@link #validateRecommend} 汇总为错误并触发重试。
     */
    private boolean isValidRec(ZyRecommendOutput.RecommendedVolunteer rv, List<Map<String, Object>> aspList) {
        if (rv == null || rv.universityName() == null) return false;
        return isValidRec(rv.universityName(), aspList);
    }

    /** 校名是否在志愿表（防编造校验用） */
    private boolean isValidRec(String universityName, List<Map<String, Object>> aspList) {
        if (universityName == null) return false;
        return aspList.stream()
            .anyMatch(a -> universityName.equals(a.get("universityName")) || universityName.equals(a.get("collegeName")));
    }

    /** V0 第一刀档位映射阈值（与提示词铁律0 对齐；若与数据服务 60/90 口径冲突，可在此单点放宽） */
    private static final double TIER_RUSH_MAX = 0.40;      // admissionRate < 0.40 → 冲刺
    private static final double TIER_STEADY_MIN = 0.40;    // 0.40 ≤ rate ≤ 0.80 → 稳妥
    private static final double TIER_STEADY_MAX = 0.80;
    private static final double TIER_SAFETY_MIN = 0.80;    // rate > 0.80 → 保底

    /**
     * V0 第三刀（方案2修订）：推荐输出合规校验，分「致命错误」与「警告」。
     *
     * <p><b>致命错误</b>（触发重试/FALLBACK）：防编造类——推荐院校不在志愿表；
     * 输出为空；无实质产出。为守住"破静默剔除"初衷，防编造仍一票否决。
     *
     * <p><b>警告</b>（不触发重试，仅记录日志并放行）：展示增强类——abandonedReasons
     * 缺失/不足/校名模糊、档位与录取概率矛盾、admissionRate 缺失。这些是模型易错、
     * 且不值得为它们牺牲整张卡片 10/11/结论的字段；不合规时保留其余核心产出继续渲染。
     */
    private List<String> validateRecommendFatal(ZyRecommendOutput out, List<Map<String, Object>> aspList) {
        List<String> errors = new ArrayList<>();
        if (out == null) {
            errors.add("推荐输出为空");
            return errors;
        }
        // 1) 每个推荐志愿必须来自志愿表（防编造，一票否决）
        ZyRecommendOutput.RecommendedVolunteer rv = out.recommendedVolunteer();
        if (rv != null && !isValidRec(rv, aspList)) {
            errors.add("推荐院校不在志愿表: " + rv.universityName());
        }
        if (out.recommendationSet() != null) {
            checkTierFatal(out.recommendationSet().rush(), "rush", errors, aspList);
            checkTierFatal(out.recommendationSet().steady(), "steady", errors, aspList);
            checkTierFatal(out.recommendationSet().safety(), "safety", errors, aspList);
        }
        return errors;
    }

    /** 展示增强类警告（abandonedReasons / 档位口径 / admissionRate 缺失）——记日志，不拦输出 */
    private List<String> validateRecommendWarn(ZyRecommendOutput out, List<Map<String, Object>> aspList) {
        List<String> warnings = new ArrayList<>();
        if (out == null) return warnings;
        // 档位与录取概率口径（模型自估易错，降为警告；防编造仍在上面的 Fatal 管）
        if (out.recommendationSet() != null) {
            checkTierWarn(out.recommendationSet().rush(), "rush", warnings);
            checkTierWarn(out.recommendationSet().steady(), "steady", warnings);
            checkTierWarn(out.recommendationSet().safety(), "safety", warnings);
        }
        // abandoned_reasons（V0 第三刀展示增强）：不足/校名问题不整组降级，只记警告
        List<ZyRecommendOutput.AbandonedReason> ars = out.abandonedReasons();
        int required = aspList.size() >= 4 ? 2 : 1;
        if (ars == null || ars.isEmpty()) {
            warnings.add("abandonedReasons 缺失（第三刀建议至少 " + required + " 所，已放行）");
        } else if (ars.size() < required) {
            warnings.add("abandonedReasons 不足 " + required + " 所，实际 " + ars.size() + "（已放行，渲染现有条目）");
        } else {
            for (int i = 0; i < ars.size(); i++) {
                ZyRecommendOutput.AbandonedReason ar = ars.get(i);
                if (ar == null || !isNotBlank(ar.universityName()) || !isNotBlank(ar.reason())) {
                    warnings.add("abandonedReasons[" + i + "] 缺少院校名或舍弃理由（将跳过渲染该条）");
                    continue;
                }
                if (!isValidRec(ar.universityName(), aspList)) {
                    warnings.add("abandonedReasons[" + i + "] 院校不在志愿表: " + ar.universityName() + "（将跳过渲染该条）");
                    continue;
                }
                if (isRecommended(out, ar.universityName())) {
                    warnings.add("abandonedReasons[" + i + "] 与推荐院校矛盾: " + ar.universityName() + "（将跳过渲染该条）");
                }
            }
        }
        return warnings;
    }

    /** 防编造：档位院校不在志愿表 → 致命错误（触发重试）。档位与概率矛盾不再在此处理。 */
    private void checkTierFatal(ZyRecommendOutput.RecommendedVolunteer rv, String slot,
                                List<String> errors, List<Map<String, Object>> aspList) {
        if (rv == null) return; // 某档位无候选可合法为空（数据服务同语义）
        if (!isValidRec(rv, aspList)) {
            errors.add("recommendationSet." + slot + " 院校不在志愿表: " + rv.universityName());
        }
    }

    /** 档位与录取概率一致性 → 警告（口径冲突/自估概率易错，不值得为它整组降级） */
    private void checkTierWarn(ZyRecommendOutput.RecommendedVolunteer rv, String slot, List<String> warnings) {
        if (rv == null) return;
        double r = rv.admissionRate();
        boolean ok = switch (slot) {
            case "rush" -> r < TIER_RUSH_MAX;
            case "steady" -> r >= TIER_STEADY_MIN && r <= TIER_STEADY_MAX;
            case "safety" -> r > TIER_SAFETY_MIN;
            default -> true;
        };
        if (r <= 0 && !Double.isNaN(r)) {
            warnings.add("recommendationSet." + slot + " admissionRate 缺失/非法(=" + r + ")，档位口径未校验（已放行）: " + rv.universityName());
        } else if (!ok) {
            warnings.add("recommendationSet." + slot + " 档位与录取概率口径不一致(=" + r + ")，已放行（铁律0建议 冲<" + TIER_RUSH_MAX
                    + "/稳" + TIER_STEADY_MIN + "~" + TIER_STEADY_MAX + "/保>" + TIER_SAFETY_MIN + "）: " + rv.universityName());
        }
    }

    /** 校名是否已出现在最终推荐（防"既推荐又放弃"自相矛盾） */
    private boolean isRecommended(ZyRecommendOutput out, String name) {
        if (out.recommendedVolunteer() != null && name.equals(out.recommendedVolunteer().universityName())) {
            return true;
        }
        if (out.recommendationSet() != null) {
            for (ZyRecommendOutput.RecommendedVolunteer r : java.util.List.of(
                    out.recommendationSet().rush(), out.recommendationSet().steady(), out.recommendationSet().safety())) {
                if (r != null && name.equals(r.universityName())) return true;
            }
        }
        return false;
    }

    /** abandonedReasons → ai map（E1 模板 10.5 节渲染，XML 转义） */
    private List<Map<String, Object>> toAbandonedList(List<ZyRecommendOutput.AbandonedReason> list,
                                                      List<Map<String, Object>> aspList,
                                                      ZyRecommendOutput out) {
        if (list == null) return java.util.Collections.emptyList();
        List<Map<String, Object>> result = new ArrayList<>();
        for (ZyRecommendOutput.AbandonedReason ar : list) {
            if (ar == null || !isNotBlank(ar.universityName()) || !isNotBlank(ar.reason())) continue;
            // 展示增强：跳过不合规条目（不在志愿表=疑似编造；与推荐重叠=自相矛盾），不整组降级
            if (!isValidRec(ar.universityName(), aspList)) continue;
            if (isRecommended(out, ar.universityName())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("universityName", escapeXml(ar.universityName()));
            m.put("reason", escapeXml(ar.reason()));
            result.add(m);
        }
        return result;
    }

    /** 专业解读 4 维度至少一项有内容（防空板块伪装 OK） */
    private static boolean hasAnyInsightText(ZyMajorInsightOutput.MajorInsight mi) {
        return isNotBlank(mi.thresholdText()) || isNotBlank(mi.subjectBridgeText())
                || isNotBlank(mi.careerPathText()) || isNotBlank(mi.riskCheckText());
    }

    private static boolean isNotBlank(String s) {
        return s != null && !s.isBlank();
    }

    /**
     * 以数据服务 recommendMajors.majors 为渲染基准，保证每个数据专业都有 insight：
     * AI 命中的一对一使用 AI 内容，未命中/字段全空的用通用兜底。
     * 匹配优先级：原始精确 → trim → 统一连续空白（→ 预留别名）；禁止子串/模糊匹配
     * （"软件工程"不得误命中"软件工程（中外合作）"）。
     *
     * @return 与数据专业顺序一致的 insight 列表及 matched/fallback/ignored 计数
     */
    @SuppressWarnings("unchecked")
    static InsightEnsured ensureMajorInsights(Map<String, Object> dataContext, List<Map<String, Object>> aiInsights) {
        List<Map<String, Object>> dataMajors = extractMajors(dataContext);
        List<Map<String, Object>> result = new ArrayList<>();
        if (dataMajors == null || dataMajors.isEmpty()) {
            // 无数据专业时无卡片5 可渲染；保留 AI 结果避免可用内容丢失
            return new InsightEnsured(new ArrayList<>(aiInsights), 0, 0, 0);
        }
        // 归一化 AI insights 并"一对一消费"建索引：一个数据专业最多消费一个 AI insight（首个有效结果优先）
        Map<String, Map<String, Object>> byNorm = new LinkedHashMap<>();
        for (Map<String, Object> ins : aiInsights) {
            String norm = normalizeMajorName(ins.get("majorName"));
            if (!norm.isEmpty() && !byNorm.containsKey(norm)) {
                byNorm.put(norm, ins);
            }
        }
        int matched = 0;
        int fallback = 0;
        for (Map<String, Object> dm : dataMajors) {
            String dataName = String.valueOf(dm.getOrDefault("majorName", ""));
            Map<String, Object> aiIns = byNorm.get(normalizeMajorName(dataName));
            if (aiIns != null) {
                Map<String, Object> ins = new LinkedHashMap<>(aiIns);
                ins.put("majorName", dataName); // 以数据服务专业名为准，保证模板精确匹配
                result.add(ins);
                matched++;
            } else {
                result.add(buildFallbackMajorInsight(dataName));
                fallback++;
            }
        }
        int ignored = aiInsights.size() - matched;
        log.info("[ZyDiagnosis] 2b专业解读匹配: dataMajors={}, aiResults={}, matched={}, fallback={}, ignored={}",
                dataMajors.size(), aiInsights.size(), matched, fallback, ignored);
        return new InsightEnsured(result, matched, fallback, ignored);
    }

    record InsightEnsured(List<Map<String, Object>> insights, int matched, int fallback, int ignored) {}

    /**
     * 专业名归一化：trim + 连续空白折叠为单空格 + 转小写。不做子串/模糊匹配。
     */
    static String normalizeMajorName(Object name) {
        if (name == null) return "";
        return name.toString().trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    /** AI 专业解读 → 渲染 Map（新旧 key 双写：模板卡片5 用旧 key visionText 等）；字段缺失做字段级补全，恒 4 维度非空 */
    static Map<String, Object> buildInsightMap(String majorName, ZyMajorInsightOutput.MajorInsight mi) {
        String[] fb = buildFallbackTexts(majorName);
        String[] src = { mi.thresholdText(), mi.subjectBridgeText(), mi.careerPathText(), mi.riskCheckText() };
        String[] filled = new String[4];
        for (int i = 0; i < 4; i++) {
            filled[i] = (src[i] != null && !src[i].isBlank()) ? escapeXml(src[i]) : fb[i];
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("majorName", majorName);
        m.put("thresholdText", filled[0]);
        m.put("subjectBridgeText", filled[1]);
        m.put("careerPathText", filled[2]);
        m.put("riskCheckText", filled[3]);
        m.put("visionText", filled[0]);
        m.put("bodyText", filled[1]);
        m.put("intentText", filled[2]);
        m.put("evalText", filled[3]);
        return m;
    }

    /**
     * 通用兜底专业解读：4 个维度均有非空文案，避免卡片5 显示"该专业个性化解读暂未生成"。
     * 仅供 AI 未命中/整体失败时兜底，不替代 AI 内容。
     */
    static Map<String, Object> buildFallbackMajorInsight(String majorName) {
        String[] fb = buildFallbackTexts(majorName);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("majorName", majorName);
        m.put("thresholdText", fb[0]);
        m.put("subjectBridgeText", fb[1]);
        m.put("careerPathText", fb[2]);
        m.put("riskCheckText", fb[3]);
        // 新旧 key 双写，兼容 V19 模板（旧 key visionText 等）
        m.put("visionText", fb[0]);
        m.put("bodyText", fb[1]);
        m.put("intentText", fb[2]);
        m.put("evalText", fb[3]);
        return m;
    }

    /** 4 维度通用兜底文案：视力体检 / 身高体能 / 意向匹配 / 个性化评价 */
    private static String[] buildFallbackTexts(String majorName) {
        String name = (majorName != null && !majorName.isBlank()) ? majorName : "该专业";
        String vision = "报考「" + name + "」通常无特殊视力要求，具体以当年招生体检指导意见为准；如有色弱、色盲等情形请结合院校招生要求综合判断。";
        String body = "「" + name + "」对身体条件一般无特殊硬性门槛，以当年体检指导意见和院校招生章程为准。";
        String intent = "结合您的选科组合、成绩与职业意向，报考「" + name + "」具备一定可行性，建议结合个人兴趣与家庭规划综合评估。";
        String eval = "「" + name + "」是本次推荐的重点专业，其录取、薪酬与就业趋势详见本报告后续部分，可据此权衡志愿梯度。";
        return new String[]{vision, body, intent, eval};
    }

    private static Map<String, Object> toVolunteerMap(ZyRecommendOutput.RecommendedVolunteer rv) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("volunteerCode", rv.volunteerCode() != null ? rv.volunteerCode() : "");
        map.put("universityName", rv.universityName() != null ? rv.universityName() : "");
        map.put("majorName", rv.majorName() != null ? rv.majorName() : "");
        map.put("admissionRate", rv.admissionRate());
        map.put("comment", rv.comment() != null ? rv.comment() : "");
        return map;
    }

    /**
     * a2(就业 Agent) 的 AI 产出暂存容器（per-invocation，仅由 a2 单线程写、并行结束后单线程读）。
     * 存在意义：让并行段(a1/a2/a2b)对共享 dataContext 严格只读，消除对
     * dataContext.recommendMajors.majors 的并发读写竞争。
     */
    private static final class EmploymentEnrichment {
        List<ZyEmploymentOutput.MajorJobs> majorJobs;
        List<ZyEmploymentOutput.MajorIndustries> majorIndustries;
        List<ZyEmploymentOutput.EmploymentFallback> employmentFallback;
    }

    /**
     * 并行段结束后，单线程把 a2 暂存的 AI 就业结果合并进 dataContext。
     * 调用点在 {@code Mono.when(a1,a2,a2b)} 之后、a3 之前，此刻已无并发读者，写入线程安全。
     */
    private void applyEmploymentEnrichment(Map<String, Object> dataContext, EmploymentEnrichment e) {
        if (e == null) return;
        if (e.majorJobs != null || e.majorIndustries != null) {
            injectMajorEnrichment(dataContext, e.majorJobs, e.majorIndustries);
        }
        if (e.employmentFallback != null && !e.employmentFallback.isEmpty()) {
            injectEmploymentFallback(dataContext, e.employmentFallback);
        }
    }

    @SuppressWarnings("unchecked")
    private void injectMajorEnrichment(Map<String, Object> dataContext,
                                        java.util.List<ZyEmploymentOutput.MajorJobs> jobsList,
                                        java.util.List<ZyEmploymentOutput.MajorIndustries> industriesList) {
        Object rm = dataContext.get("recommendMajors");
        if (!(rm instanceof Map<?, ?> rawRm)) return;
        Map<String, Object> rmMap = (Map<String, Object>) rawRm;
        Object majorsObj = rmMap.get("majors");
        if (!(majorsObj instanceof java.util.List<?> majors)) return;
        int jc = 0, ic = 0;
        if (jobsList != null) for (var mj : jobsList) {
            for (Object item : majors) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> major = (Map<String, Object>) item;
                if (mj.majorName().equals(major.get("majorName"))) {
                    java.util.List<Map<String, Object>> jl = new ArrayList<>();
                    for (var jd : mj.jobs()) {
                        Map<String, Object> jm = new LinkedHashMap<>();
                        jm.put("name", jd.name()); jm.put("badge", jd.badge());
                        jm.put("salary", jd.salary()); jm.put("demand", jd.demand());
                        jm.put("desc", jd.desc());
                        if (jd.tags() != null) jm.put("tags", jd.tags());
                        jl.add(jm);
                    }
                    major.put("jobs", jl); jc++; break;
                }
            }
        }
        if (industriesList != null) for (var mi : industriesList) {
            for (Object item : majors) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> major = (Map<String, Object>) item;
                if (mi.majorName().equals(major.get("majorName"))) {
                    java.util.List<Map<String, Object>> il = new ArrayList<>();
                    for (var ii : mi.industries()) {
                        Map<String, Object> im = new LinkedHashMap<>();
                        im.put("name", ii.name()); im.put("pct", ii.pct());
                        il.add(im);
                    }
                    major.put("industries", il); ic++; break;
                }
            }
        }
        rmMap.put("aiGenerated", true);
        log.info("[ZyDiagnosis] 卡片8/9 AI补全: industries={}, jobs={}", ic, jc);
    }

    /**
     * 就业率兜底注入 — 当数据服务未提供 employmentRate/empGrowth 时，用 AI 估算值填充。
     * 仅覆盖缺失字段，已有真实数据的专业不覆盖。
     * 薪酬类 AI 估算值须通过合理性校验（专科/本科分层区间），失真值拒绝注入（宁缺勿错）——
     * 湖北专科报告曾出现学前教育应届起薪 10.7 万/年的 AI 编造值。
     */
    @SuppressWarnings("unchecked")
    private void injectEmploymentFallback(Map<String, Object> dataContext,
                                          java.util.List<ZyEmploymentOutput.EmploymentFallback> fallbackList) {
        Object rm = dataContext.get("recommendMajors");
        if (!(rm instanceof Map<?, ?> rawRm)) return;
        Map<String, Object> rmMap = (Map<String, Object>) rawRm;
        Object majorsObj = rmMap.get("majors");
        if (!(majorsObj instanceof java.util.List<?> majors)) return;
        String batch = String.valueOf(dataContext.getOrDefault("batch", ""));
        boolean zhuanke = batch.contains("专科");
        double salaryMax = zhuanke ? FALLBACK_SALARY_MAX_ZHUANKE : FALLBACK_SALARY_MAX;
        double threeMax = zhuanke ? FALLBACK_THREE_MAX_ZHUANKE : FALLBACK_THREE_MAX;
        double fiveMax = zhuanke ? FALLBACK_FIVE_MAX_ZHUANKE : FALLBACK_FIVE_MAX;
        int fc = 0;
        boolean salaryInjected = false;
        for (var fb : fallbackList) {
            for (Object item : majors) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> major = (Map<String, Object>) item;
                if (fb.majorName().equals(major.get("majorName"))) {
                    boolean injected = false;
                    if (isMissing(major.get("employmentRate")) && fb.employmentRate() != null && !fb.employmentRate().isBlank()) {
                        major.put("employmentRate", fb.employmentRate());
                        major.put("employmentAiGenerated", true); // 模板区块7 渲染"（AI估算）"角标（V118）
                        injected = true;
                    }
                    if (isMissing(major.get("empGrowth")) && fb.empGrowth() != null && !fb.empGrowth().isBlank()) {
                        major.put("empGrowth", fb.empGrowth());
                        major.put("employmentAiGenerated", true); // 模板区块7 渲染"（AI估算）"角标（V118）
                        injected = true;
                    }
                    Double salary = sanitizeFallbackSalary(fb.avgSalary(), salaryMax, "avgSalary", fb.majorName());
                    if (isMissing(major.get("avgSalary")) && salary != null) {
                        major.put("avgSalary", salary);
                        injected = true;
                        salaryInjected = true;
                    }
                    Double three = sanitizeFallbackSalary(fb.avgThreeSalary(), threeMax, "avgThreeSalary", fb.majorName());
                    if (isMissing(major.get("avgThreeSalary")) && three != null) {
                        major.put("avgThreeSalary", three);
                        injected = true;
                        salaryInjected = true;
                    }
                    Double five = sanitizeFallbackSalary(fb.avgFiveSalary(), fiveMax, "avgFiveSalary", fb.majorName());
                    if (isMissing(major.get("avgFiveSalary")) && five != null) {
                        major.put("avgFiveSalary", five);
                        injected = true;
                        salaryInjected = true;
                    }
                    if (injected) fc++;
                    break;
                }
            }
        }
        if (fc > 0) log.info("[ZyDiagnosis] 就业率AI兜底: {} 个专业已补全", fc);
        // 薪酬含 AI 估算值 → 置位标记，模板薪酬来源声明条件化（V117）
        if (salaryInjected) rmMap.put("salaryAiGenerated", true);
    }

    /** AI 兜底薪酬合理性下限（年薪，元）：应届起薪低于 2.4 万视为编造 */
    private static final double FALLBACK_SALARY_MIN = 24_000;
    /** 非专科上限：应届 15 万 / 3 年 30 万 / 5 年 50 万 */
    private static final double FALLBACK_SALARY_MAX = 150_000;
    private static final double FALLBACK_THREE_MAX = 300_000;
    private static final double FALLBACK_FIVE_MAX = 500_000;
    /** 专科上限（与 V116 prompt 分层区间对齐）：应届 8 万 / 3 年 14.4 万 / 5 年 20 万 */
    private static final double FALLBACK_SALARY_MAX_ZHUANKE = 80_000;
    private static final double FALLBACK_THREE_MAX_ZHUANKE = 144_000;
    private static final double FALLBACK_FIVE_MAX_ZHUANKE = 200_000;

    /**
     * AI 兜底薪酬合理性校验：超出区间返回 null（拒绝注入，模板显示暂无）。
     * 仅校验 AI 估算值；数据服务原值不经此方法（注入侧只覆盖缺失字段）。
     */
    private static Double sanitizeFallbackSalary(Double v, double max, String field, String majorName) {
        if (v == null || v <= 0) return null;
        if (v < FALLBACK_SALARY_MIN || v > max) {
            log.warn("[ZyDiagnosis] AI兜底薪酬失真已拦截: major={}, field={}, value={}, 合理区间[{},{}]",
                    majorName, field, v, (long) FALLBACK_SALARY_MIN, (long) max);
            return null;
        }
        return v;
    }

    /** 判断字段是否缺失（null/空字符串/数字0） */
    private static boolean isMissing(Object val) {
        if (val == null) return true;
        if (val instanceof String s) return s.isBlank() || "0".equals(s) || "-".equals(s);
        if (val instanceof Number n) return n.doubleValue() == 0;
        return false;
    }

    private String buildRationalityPrompt(Map<String, Object> ctx, List<Map<String, Object>> aspList) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n").append(serializeAspirations(aspList));
        // 新增: requiredSubjects 注入 (卡2 subjectMatch 判断依据)
        Object reqSubjects = ctx.get("requiredSubjects");
        if (reqSubjects != null) {
            sb.append("\n## 专业选科要求\n```json\n").append(toJson(reqSubjects)).append("\n```\n");
        }
        sb.append("\n## 省份\n").append(ctx.getOrDefault("province",""));
        sb.append("\n## 批次\n").append(ctx.getOrDefault("batch",""));
        sb.append("\n## 选科大类\n").append(ctx.getOrDefault("subjectType",""));
        sb.append("\n## 输出要求\n");
        sb.append("请生成合理性诊断JSON，rationalityCheck必须包含以下6个字段，每个字段值为\"关键词，详细分析描述\"格式：\n");
        sb.append("1. subjectMatch: \"匹配\"或\"不匹配\"开头，分析考生选科与志愿专业选科要求的匹配情况\n");
        sb.append("2. tierReasonable: \"合理\"或\"不合理\"开头，分析冲/稳/保梯度结构是否合理\n");
        sb.append("3. lackSafeVolunteer: \"安全\"或\"不足\"开头，分析保底志愿是否充足，滑档风险评估\n");
        sb.append("4. noAdjustmentSelected: \"已勾选\"或\"未勾选\"开头，分析是否服从调剂及其退档风险\n");
        sb.append("5. majorFocused: \"聚焦\"或\"分散\"开头，分析专业方向是否聚焦、有无明确职业规划\n");
        sb.append("6. tooConcentratedRegion: \"分散\"或\"集中\"开头，分析志愿地域分布是否过度集中\n");
        sb.append("每个字段的描述部分至少30字，给出具体分析和建议。\n");
        sb.append("\n## 输出硬性要求\n");
        sb.append("1. 只输出诊断JSON，禁止输出任何内部字段名、枚举值或拼音（如 cwbType、CHONG/WEN/BAO/NAN/YI 等），冲稳保一律用中文\"冲/稳/保/难/易/新\"表述。\n");
        sb.append("2. 禁止输出 markdown 残留（**、#、```、| 表格等）、JSON 之外的说明或调试信息。\n");
        sb.append("3. 用词规范无错别字（注意\"易\"不要写成\"医\"），中文标点统一全角。\n");
        // 省份配额约束：先查考生所在地区高考规则，再据此分辨志愿数与专业数
        String quota = buildProvinceQuotaHint(ctx);
        if (!quota.isEmpty()) {
            sb.append("\n").append(quota);
        }
        return sb.toString();
    }

    /**
     * 从 student.provinceRule 提取该考生所在省份本批次的志愿/专业配额，作为硬约束注入 prompt。
     * 解决志愿与专业被混淆的问题：必须"先查地区规则，再按规则分辨"。
     */
    @SuppressWarnings("unchecked")
    private String buildProvinceQuotaHint(Map<String, Object> ctx) {
        Object studentObj = ctx.get("student");
        if (!(studentObj instanceof Map<?, ?> student)) return "";
        Object ruleObj = student.get("provinceRule");
        if (!(ruleObj instanceof Map<?, ?> rule)) return "";
        Object province = ctx.getOrDefault("province", "");
        Object batch = rule.get("batch");
        Object aspirationNum = rule.get("aspirationNum");
        Object majorNum = rule.get("majorNum");
        Object note = rule.get("note");
        boolean hasNote = note != null && !note.toString().isBlank();
        if (aspirationNum == null && majorNum == null && !hasNote) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("## ⚠️ 该考生所在省份志愿填报配额（必须先据此分析，禁止凭空设定）\n");
        if (province != null && !province.toString().isBlank()) {
            sb.append("- 省份: ").append(province).append("\n");
        }
        if (batch != null) sb.append("- 批次: ").append(batch).append("\n");
        if (aspirationNum != null) {
            sb.append("- 本批次允许填报 ").append(aspirationNum).append(" 个【志愿】（一个志愿=一个院校/院校专业组）\n");
        }
        if (majorNum != null) {
            sb.append("- 每个志愿最多可填报 ").append(majorNum).append(" 个【专业】（专业是志愿内部子项）\n");
        }
        if (hasNote) {
            sb.append("- 官方省份规则原文（数据服务 strategy_guide）：").append(note).append("\n");
        }
        if (aspirationNum == null && majorNum == null) {
            sb.append("- 请依据上述官方原文判定该省志愿总数与每志愿可报专业数，再据此分析\n");
        }
        sb.append("- 硬规则：统计志愿数量务必按志愿(院校/院校专业组)计数；专业数量不得计入志愿数量。");
        sb.append("分析\"志愿是否填满/梯度/滑档风险\"均以本批次允许的志愿总数为基准。\n");
        return sb.toString();
    }

    private String buildEmploymentPrompt(Map<String, Object> ctx) {
        StringBuilder sb = new StringBuilder();
        Object recommendMajors = ctx.get("recommendMajors");
        List<?> majors = null;
        if (recommendMajors instanceof Map<?, ?> rm) {
            Object m = rm.get("majors");
            if (m instanceof List<?> list) majors = list;
        }
        if (majors != null && !majors.isEmpty()) {
            sb.append("## 推荐专业薪酬与就业数据\n```json\n").append(toJson(majors)).append("\n```\n");
            sb.append("字段说明: avgSalary=起薪年薪, avgThreeSalary=3年年薪, avgFiveSalary=5年年薪, employmentRate=就业率, careers=推荐职业\n");
            // 显式列出数据缺失的专业，确保 AI 生成兜底
            sb.append("\n## ⚠️ 以下专业数据不完整，必须在 employmentFallback 中输出兜底估算：\n");
            for (Object item : majors) {
                if (item instanceof Map<?, ?> m) {
                    boolean missingRate = isMissing(m.get("employmentRate"));
                    boolean zeroSalary = isMissing(m.get("avgSalary"));
                    if (missingRate || zeroSalary) {
                        sb.append("- ").append(m.get("majorName")).append(": ");
                        if (missingRate) sb.append("就业率缺失 ");
                        if (zeroSalary) sb.append("薪资为0(缺失)");
                        sb.append("\n");
                    }
                }
            }
        } else {
            sb.append("## 专业列表\n```json\n").append(toJson(ctx.getOrDefault("majorList", "数据缺失"))).append("\n```\n");
        }
        sb.append("\n## 输出格式\n");
        sb.append("生成如下JSON。注意 employmentFallback 必须与专业列表逐一对应，数据已有的原样保留，缺失的估算填补：\n\n");
        sb.append("```json\n{\n");
        sb.append("  \"majorEmploymentAnalysis\": \"...\",\n");
        sb.append("  \"employmentTrend\": { \"overallTrend\": \"...\" },\n");
        sb.append("  \"majorJobs\": [ { \"majorName\": \"专业名\", \"jobs\": [...] } ],\n");
        sb.append("  \"majorIndustries\": [ { \"majorName\": \"专业名\", \"industries\": [...] } ],\n");
        sb.append("  \"employmentFallback\": [\n");
        if (majors != null) {
            for (int i = 0; i < majors.size(); i++) {
                Object item = majors.get(i);
                if (item instanceof Map<?, ?> m) {
                    Object nameObj = m.get("majorName");
                    String name = nameObj != null ? nameObj.toString() : "?";
                    Object er = m.get("employmentRate");
                    Object eg = m.get("empGrowth");
                    Object as = m.get("avgSalary");
                    Object at = m.get("avgThreeSalary");
                    Object af = m.get("avgFiveSalary");
                    boolean hasRate = !isMissing(er);
                    boolean hasGrowth = !isMissing(eg);
                    boolean hasSalary = !isMissing(as);
                    String rateVal = hasRate ? String.valueOf(er) : "???请估算";
                    String growthVal = hasGrowth ? String.valueOf(eg) : "???请估算";
                    // 薪资为年薪数值；缺失时输出 0，由 AI 用估算值替换
                    Number asNum = hasSalary && as instanceof Number ? (Number) as : 0;
                    Number atNum = !isMissing(at) && at instanceof Number ? (Number) at : 0;
                    Number afNum = !isMissing(af) && af instanceof Number ? (Number) af : 0;
                    String comma = (i < majors.size() - 1) ? "," : "";
                    sb.append("    { \"majorName\": \"").append(name).append("\", ")
                      .append("\"employmentRate\": \"").append(rateVal).append("\", ")
                      .append("\"empGrowth\": \"").append(growthVal).append("\", ")
                      .append("\"avgSalary\": ").append(asNum).append(", ")
                      .append("\"avgThreeSalary\": ").append(atNum).append(", ")
                      .append("\"avgFiveSalary\": ").append(afNum).append(" }").append(comma).append("\n");
                }
            }
        }
        sb.append("  ]\n}\n```\n\n");
        sb.append("规则：\n");
        sb.append("- majorName 必须与上面专业列表完全一致\n");
        sb.append("- 已有 employmentRate/empGrowth/薪资 数据的专业，原样保留不要改\n");
        sb.append("- 标记为 \"???请估算\" 的字段，必须用行业知识估算后替换（如 employmentRate: \"85%-92%\"，empGrowth: \"稳定增长5-8%\"）\n");
        sb.append("- 薪资(avgSalary/avgThreeSalary/avgFiveSalary)为 0 的字段，必须用估算值替换。估算必须符合培养层次真实水平：本科专业应届起薪参考 60000-120000，专科/高职专业应届起薪参考 40000-80000，三年/五年薪资按 1.3-1.8 / 1.8-2.5 倍合理推算，严禁超出所属层次区间\n");
        sb.append("- 严禁删除或遗漏任何专业条目\n");
        sb.append("\n## 输出硬性要求\n");
        sb.append("1. 只输出专业就业JSON，禁止输出任何内部字段名、枚举值或拼音标注。\n");
        sb.append("2. 禁止输出 markdown 残留（**、#、```、| 表格等）、JSON 之外的说明或调试信息。\n");
        sb.append("3. 用词规范无错别字，中文标点统一全角。\n");
        return sb.toString();
    }

    private String buildMajorInsightPrompt(Map<String, Object> ctx) {
        StringBuilder sb = new StringBuilder();
        Object recommendMajors = ctx.get("recommendMajors");
        List<?> majors = null;
        Object conditionData = null;
        if (recommendMajors instanceof Map<?, ?> rm) {
            Object m = rm.get("majors");
            if (m instanceof List<?> list) majors = list;
            conditionData = rm.get("conditionData");
        }
        if (majors == null || majors.isEmpty()) {
            throw new RuntimeException("推荐专业列表为空，无法生成专业解读");
        }
        sb.append("## 推荐专业列表\n```json\n").append(toJson(majors)).append("\n```\n");
        sb.append("\n## 考生条件数据(conditionData)\n```json\n")
          .append(toJson(conditionData != null ? conditionData : "数据缺失")).append("\n```\n");
        sb.append("\n请生成专业深度解读JSON（严格格式: {\"majorInsights\": [{...}]}，禁止裸数组）。\n");
        sb.append("\n## 输出硬性要求\n");
        sb.append("1. 只输出专业解读JSON，禁止输出任何内部字段名、枚举值或拼音标注。\n");
        sb.append("2. 禁止输出 markdown 残留（**、#、```、| 表格等）、JSON 之外的说明或调试信息。\n");
        sb.append("3. 用词规范无错别字，中文标点统一全角。\n");
        sb.append("4. **严格控制篇幅**：thresholdText≤90字、subjectBridgeText≤100字、careerPathText≤90字、riskCheckText≤90字；每个专业只用简短要点句，严禁展开成长段落，整个 majorInsights 输出务必精简。\n");
        sb.append("5. **必须输出完整合法 JSON**：确保所有括号/引号闭合、字段完整无缺失，宁可精简也不要截断；输出会被程序直接解析，JSON 非法即整段作废。\n");
        return sb.toString();
    }

    private String buildRecommendPrompt(Map<String, Object> ctx, List<Map<String, Object>> aspList,
                                         Map<String, Object> ai, Map<String, String> meta) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n").append(serializeAspirations(aspList));
        sb.append("\n**铁律(最重要)**：冲/稳/保推荐院校必须来自【志愿表(全量)】；数据服务推荐志愿/专业历年录取数据中的院校，仅当其在志愿表内才可引用，严禁推荐志愿表之外的院校。若某档位在志愿表内找不到合适院校，宁可该档位留空，也不得引用志愿表外的院校。\n");
        Object recommendMajors = ctx.get("recommendMajors");
        if (recommendMajors != null) {
            Object filtered = filterRecommendMajorsToTable(recommendMajors, aspList);
            if (filtered != null) {
                sb.append("\n## 数据服务推荐志愿(冲/稳/保，仅保留【志愿表内】院校，引用此结果, 不要改写院校名和专业名)\n```json\n")
                  .append(toJson(filtered)).append("\n```\n");
            }
        }
        Object admissionHistory = ctx.get("majorAdmissionHistory");
        if (admissionHistory != null) {
            sb.append("\n## 专业历年录取数据(引用)\n```json\n").append(toJson(admissionHistory)).append("\n```\n");
            sb.append("\n**重要**: 基于上述历史录取数据（planNum/minRank/minScore），从中选取minRank与考生位次最接近的专业作为推荐志愿（录取概率最高），并给出基于历史趋势的录取概率（admissionRate为0-1小数）。\n");
        }
        if ("OK".equals(meta.get("rationality"))) {
            Object rc = ai.get("rationalityCheck");
            sb.append("\n## 合理性结论摘要\n");
            if (rc != null) {
                String s = toJson(rc);
                sb.append(s, 0, Math.min(200, s.length()));
            }
            sb.append("\n");
        } else {
            sb.append("\n## 注意\n合理性结论缺失，总结中不得断言填报合理性。\n");
        }
        sb.append("\n请生成推荐与总结JSON。必要时使用 query_university_info 查询院校录取位次。\n");
        sb.append("\n## 输出硬性要求\n");
        sb.append("1. 只输出推荐与总结JSON，禁止输出任何内部字段名、枚举值或拼音（如 cwbType、CHONG/WEN/BAO/NAN/YI 等），冲稳保一律用中文\"冲/稳/保/难/易/新\"表述。\n");
        sb.append("2. 禁止输出 markdown 残留（**、#、```、| 表格等）、JSON 之外的说明或调试信息。\n");
        sb.append("3. 用词规范无错别字（注意\"易\"不要写成\"医\"），中文标点统一全角。\n");
        // 省份配额约束：先查考生所在地区高考规则，再据此分辨志愿数与专业数
        String quota2 = buildProvinceQuotaHint(ctx);
        if (!quota2.isEmpty()) {
            sb.append("\n").append(quota2);
        }
        return sb.toString();
    }

    /**
     * 过滤数据服务推荐志愿：仅保留院校在考生志愿表内的条目。
     *
     * <p>生产问题背景：prompt 原指示"引用此结果"（数据服务推荐志愿），但防编造校验只认志愿表；
     * 数据服务推荐可能含志愿表外院校（如按分数推荐的高职院校），导致模型引用后触发致命校验、
     * 重试仍重犯 → 推荐板块整体降级（卡片10~12）。本方法在拼 prompt 前把推荐候选过滤为志愿表子集，
     * 从机制上消除 prompt 与校验的矛盾。全部不在志愿表时返回 null（不注入该段，避免误导模型）。
     */
    private Object filterRecommendMajorsToTable(Object recommendMajors, List<Map<String, Object>> aspList) {
        if (!(recommendMajors instanceof Map<?, ?> rm)) {
            return recommendMajors;
        }
        Object rawMajors = rm.get("majors");
        if (!(rawMajors instanceof List<?> majors)) {
            return recommendMajors;
        }
        List<Object> kept = new ArrayList<>();
        for (Object item : majors) {
            if (item instanceof Map<?, ?> m && isInAspiration(m.get("universityName"), aspList)) {
                kept.add(item);
            }
        }
        if (kept.isEmpty()) {
            return null;
        }
        Map<Object, Object> filtered = new LinkedHashMap<>(rm);
        filtered.put("majors", kept);
        return filtered;
    }

    /** 院校名是否在考生志愿表（universityName / collegeName 精确匹配，与防编造校验口径一致） */
    private static boolean isInAspiration(Object universityName, List<Map<String, Object>> aspList) {
        if (universityName == null) {
            return false;
        }
        String name = universityName.toString();
        return aspList.stream()
                .anyMatch(a -> name.equals(str(a.get("universityName"))) || name.equals(str(a.get("collegeName"))));
    }

    /**
     * 序列化志愿表给 AI：以"志愿组"为计数单位，组内展开专业，避免把专业数误当志愿数。
     *
     * 背景：dataContext 的 majorHistory.majors 是"专业展开"的扁平列表（一个专业一条），
     * 若逐条编号会被 AI 统计成"每行一个志愿"，导致 20 个志愿组/63 个专业 被误报为 63 个志愿。
     * 这里按志愿组（优先 universityName/collegeName + majorGroupCode/enrollmentCode，退化为仅院校名）
     * 归并，序列化为"志愿N|院校|冲稳保|专业1、专业2…"，并在开头明确志愿组总数与专业总数。
     *
     * 兼容两种输入：
     *  - 志愿组级：每条含 majors 数组（一组一个志愿）；
     *  - 专业级：每条一个专业（按志愿组归并）。
     */
    private String serializeAspirations(List<Map<String, Object>> list) {
        List<Group> groups = new ArrayList<>();
        Map<String, Integer> indexByKey = new LinkedHashMap<>();
        int majorCount = 0;
        for (Map<String, Object> a : list) {
            if (a == null) continue;
            String college = str(a.get("universityName"));
            if (college.isEmpty()) college = str(a.get("collegeName"));
            String cwb = cwbLabel(String.valueOf(a.getOrDefault("cwbType", "")));
            String isAdjust = str(a.getOrDefault("isAdjust", ""));
            Object majorsArr = a.get("majors");

            if (majorsArr instanceof List<?> ml && !ml.isEmpty()) {
                // 志愿组级输入：一条=一个志愿组
                Group g = new Group(college, cwb, isAdjust, new ArrayList<>());
                for (Object m : ml) {
                    if (m instanceof Map<?, ?> mm) {
                        String mn = str(mm.get("majorName"));
                        if (!mn.isEmpty()) { g.majorNames.add(mn); majorCount++; }
                    }
                }
                groups.add(g);
            } else {
                // 专业级输入：按志愿组键归并
                String major = str(a.get("majorName"));
                if (major.isEmpty()) continue;
                majorCount++;
                String key = college + "|" + str(a.get("majorGroupCode")) + "|" + str(a.get("enrollmentCode"));
                Integer idx = indexByKey.get(key);
                if (idx == null) {
                    Group g = new Group(college, cwb, isAdjust, new ArrayList<>());
                    g.majorNames.add(major);
                    groups.add(g);
                    indexByKey.put(key, groups.size() - 1);
                } else {
                    Group g = groups.get(idx);
                    g.majorNames.add(major);
                    // 组内后续专业若带冲稳保标签则补充（首条已有标签时保持）
                    if (!cwb.isEmpty() && g.cwb.isEmpty()) g.cwb = cwb;
                }
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("（考生志愿表共 ").append(groups.size()).append(" 个志愿，内含 ").append(majorCount)
          .append(" 个专业；1 个志愿 = 1 个志愿组，组内可含多个专业。统计志愿数量时一律按志愿组计数，禁止把专业数当作志愿数。")
          .append("该考生所在省份本批次允许填报的志愿总数与每志愿专业数上限，见下方【志愿填报配额】，请据此判断志愿是否填满、梯度是否合理）\n");
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            sb.append("志愿").append(i + 1).append("|")
              .append(g.college.isEmpty() ? "-" : g.college).append("|")
              .append(g.cwb.isEmpty() ? "-" : g.cwb).append("|")
              .append(String.join("、", g.majorNames)).append("|")
              .append(g.isAdjust.isEmpty() ? "-" : g.isAdjust).append("\n");
        }
        return sb.toString();
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    /** 一个志愿组：院校 + 冲稳保标签 + 是否服从调剂 + 组内专业名列表 */
    private static final class Group {
        final String college;
        String cwb;
        final String isAdjust;
        final List<String> majorNames;
        Group(String college, String cwb, String isAdjust, List<String> majorNames) {
            this.college = college == null ? "" : college;
            this.cwb = cwb == null ? "" : cwb;
            this.isAdjust = isAdjust == null ? "" : isAdjust;
            this.majorNames = majorNames == null ? new ArrayList<>() : majorNames;
        }
    }

    /**
     * 将 cwbType 内部枚举值转为中文标签，避免拼音（CHONG/WEN/BAO）泄露给 AI 或展示给用户
     */
    private static String cwbLabel(String code) {
        if (code == null) return "";
        return switch (code.trim().toUpperCase()) {
            case "CHONG" -> "冲";
            case "WEN" -> "稳";
            case "BAO" -> "保";
            case "NAN" -> "难";
            case "YI" -> "易";
            case "NEW" -> "新";
            default -> code;
        };
    }

    private static final Map<String, String> RATIONALITY_KEY_MAP = Map.ofEntries(
        Map.entry("选科匹配", "subjectMatch"), Map.entry("梯度合理性", "tierReasonable"),
        Map.entry("保底志愿", "lackSafeVolunteer"), Map.entry("服从调剂", "noAdjustmentSelected"),
        Map.entry("专业聚焦度", "majorFocused"), Map.entry("地域分布", "tooConcentratedRegion"),
        Map.entry("志愿梯度", "tierReasonable"), Map.entry("调剂情况", "noAdjustmentSelected")
    );

    @SuppressWarnings("unchecked")
    static Map<String, Object> toMap(Object obj) {
        if (obj instanceof Map) {
            Map<String, Object> result = new java.util.LinkedHashMap<>();
            for (var entry : ((Map<String, Object>) obj).entrySet()) {
                String key = RATIONALITY_KEY_MAP.getOrDefault(entry.getKey(), entry.getKey());
                Object val = entry.getValue();
                if (val instanceof String s) val = escapeXml(s);
                result.put(key, val);
            }
            return result;
        }
        if (obj instanceof List list) {
            Map<String, Object> result = new java.util.LinkedHashMap<>();
            for (Object item : list) {
                if (item instanceof Map<?,?> m) {
                    Object labelObj = m.get("key");
                    if (labelObj == null) labelObj = m.get("item");
                    if (labelObj == null) labelObj = m.get("keyword");
                    if (labelObj == null) labelObj = m.get("label");
                    if (labelObj == null) labelObj = m.get("field");
                    if (labelObj == null) labelObj = m.get("name");
                    if (labelObj == null) {
                        for (String k : RATIONALITY_KEY_MAP.values()) {
                            if (m.containsKey(k)) { labelObj = k; break; }
                        }
                    }
                    Object val = m.get("detail");
                    if (val == null) val = m.get("result");
                    if (val == null) val = m.get("value");
                    Object shortVal = m.get("value");
                    if (shortVal == null && labelObj instanceof String ls && m.containsKey(ls)) {
                        shortVal = m.get(ls);
                    }
                    if (shortVal != null && val != null && val != shortVal) {
                        val = shortVal.toString() + "，" + val.toString();
                    }
                    if (labelObj != null && val != null) {
                        String rawLabel = labelObj.toString();
                        String extraKeyword = "";
                        int commaIdx = rawLabel.indexOf("，");
                        if (commaIdx < 0) commaIdx = rawLabel.indexOf(",");
                        if (commaIdx > 0) {
                            extraKeyword = rawLabel.substring(commaIdx + 1).trim();
                            rawLabel = rawLabel.substring(0, commaIdx).trim();
                        }
                        String englishKey = RATIONALITY_KEY_MAP.getOrDefault(rawLabel, rawLabel);
                        String text = val.toString();
                        // Prepend keyword extracted from item value if not already present
                        if (!extraKeyword.isEmpty() && !text.startsWith(extraKeyword)) {
                            text = extraKeyword + "，" + text;
                        }
                        text = text.replaceFirst("。", "，");
                        text = text.replaceAll("\\bisAdjust\\b", "服从调剂");
                        text = text.replaceAll("\\brequiredSubjects\\b", "选科要求");
                        text = text.replaceAll("\\bminRank\\b", "最低位次");
                        text = text.replaceAll("字段均为false", "均未勾选");
                        text = text.replaceAll("字段为false", "未勾选");
                        text = text.replace("&", "&amp;").replace("<", "&lt;");
                        result.put(englishKey, text);
                    }
                }
            }
            return result.isEmpty() ? Map.of() : result;
        }
        return Map.of();
    }

    static String escapeXml(String s) {
        if (s == null) return null;
        return s.replace("&", "&amp;").replace("<", "&lt;");
    }

    private String toJson(Object obj) {
        try { return objectMapper.writeValueAsString(obj); } catch (Exception e) { return String.valueOf(obj); }
    }

    private String buildFinalAiMap(Map<String, Object> dataContext, Map<String, Object> ai, Map<String, String> meta, Map<String, String> fallback) {
        boolean allOk = meta.values().stream().allMatch(v -> "OK".equals(v) || "SKIPPED".equals(v));
        boolean allFailed = meta.values().stream().filter(v -> !"SKIPPED".equals(v)).allMatch("FALLBACK"::equals);
        meta.put("overall", allFailed ? "ALL_FAILED" : allOk ? "OK" : "PARTIAL");

        // 生成 3 张图表 PNG → base64 (D23 自包含, XChart 服务端渲染)
        generateCharts(dataContext, ai, meta);

        // 卡片10: 冲稳保数据服务优先，AI 补缺（数据服务返回字符串时用 Agent 3 输出填充）
        Object dsRec = dataContext.get("recommendation");
        Object aiRecSet = "OK".equals(meta.get("recommend")) ? ai.get("recommendationSet") : null;
        if (aiRecSet instanceof Map<?, ?> aiRec && !aiRec.isEmpty()) {
            Map<String, Object> merged = new LinkedHashMap<>();
            for (String key : new String[]{"rush", "steady", "safety"}) {
                Object dsVal = (dsRec instanceof Map<?, ?> m) ? m.get(key) : null;
                Object aiVal = aiRec.get(key);
                // 数据服务返回对象(hash)时优先使用，否则用 AI 补缺
                if (dsVal instanceof Map) {
                    merged.put(key, dsVal);
                } else if (aiVal instanceof Map) {
                    merged.put(key, aiVal);
                    log.info("[ZyDiagnosis] {} 数据服务缺失，已用Agent 3补缺", key);
                }
            }
            if (!merged.isEmpty()) {
                dataContext.put("recommendation", merged);
            }
        }

        ai.put("meta", meta);
        ai.put("fallback", fallback);
        try {
            return objectMapper.writeValueAsString(ai);
        } catch (Exception e) {
            log.error("[ZyDiagnosis] 最终JSON序列化失败: {}", e.getMessage());
            return "{}";
        }
    }

    private void generateCharts(Map<String, Object> dataContext, Map<String, Object> ai, Map<String, String> meta) {
        try {
            // 图表数据来自数据服务 recommendMajors.majors（纯数据可视化），
            // 不依赖 employment Agent 是否成功（AI 是增强，不是渲染前提）。
            // 优先从数据服务 recommendMajors.majors 提取专业薪资数据（salaryTrendList 不会在生产环境写入）
            List<Map<String, Object>> majors = extractMajors(dataContext);

            // 主路径：内联 SVG 折线图（openhtmltopdf 兼容性更好）
            if (majors != null && !majors.isEmpty()) {
                Map<String, Object> salaryChart = com.fkw.reportengine.render.SvgChartAssembler.salaryChart(majors);
                if (salaryChart != null) ai.put("salaryChart", salaryChart);

                Map<String, Object> empChart = com.fkw.reportengine.render.SvgChartAssembler.employmentChart(majors);
                if (empChart != null) ai.put("empChart", empChart);
            }

            // 降级路径：PNG 位图（供无 SVG 支持的渲染器使用）
            // 薪资趋势 PNG
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> salaryList = (List<Map<String, Object>>) dataContext.get("salaryTrendList");
            if (salaryList != null && !salaryList.isEmpty()) {
                String chart = com.fkw.reportengine.render.ChartRenderer.renderSalaryTrend(salaryList);
                if (chart != null) ai.put("chart_salary_png", chart);
            } else if (majors != null && !majors.isEmpty()) {
                String chart = com.fkw.reportengine.render.ChartRenderer.renderSalaryTrend(majors);
                if (chart != null) ai.put("chart_salary_png", chart);
            }

            // 就业趋势 PNG
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> empByMajor = (List<Map<String, Object>>) dataContext.get("employmentByMajor");
            if (empByMajor != null && !empByMajor.isEmpty()) {
                String chart = com.fkw.reportengine.render.ChartRenderer.renderEmploymentTrend(empByMajor);
                if (chart != null) ai.put("chart_employment_png", chart);
            } else if (majors != null && !majors.isEmpty()) {
                String chart = com.fkw.reportengine.render.ChartRenderer.renderEmploymentTrend(majors);
                if (chart != null) ai.put("chart_employment_png", chart);
            }

            if ("OK".equals(meta.get("recommend"))) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> admissionList = (List<Map<String, Object>>) dataContext.get("admissionTrendList");
                if (admissionList != null && !admissionList.isEmpty()) {
                    String chart = com.fkw.reportengine.render.ChartRenderer.renderAdmissionTrend(admissionList);
                    if (chart != null) ai.put("chart_admission_png", chart);
                }
            }
        } catch (Exception e) {
            log.warn("[ZyDiagnosis] 图表生成失败(非致命): {}", e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> extractMajors(Map<String, Object> dataContext) {
        Object recommendMajors = dataContext.get("recommendMajors");
        if (recommendMajors instanceof Map<?, ?> rm) {
            Object majorsObj = rm.get("majors");
            if (majorsObj instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map) {
                return (List<Map<String, Object>>) list;
            }
        }
        return null;
    }
}
