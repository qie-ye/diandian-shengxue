package com.fkw.reportengine.appscope.orchestrator;

import com.fkw.common.ErrorCode;
import com.fkw.common.ApiException;
import com.fkw.reportengine.appscope.builder.ReportAgentBuilder;
import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import com.fkw.reportengine.appscope.output.ZyRationalityOutput;
import com.fkw.reportengine.appscope.output.ZyEmploymentOutput;
import com.fkw.reportengine.appscope.output.ZyRecommendOutput;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.*;

/**
 * 志愿分析报告三Agent编排器
 *
 * 时序: 1(合理性) -> 3(推荐)      2(就业, 独立并行)
 * 降级: 每组独立 45s 超时 -> onErrorResume(fallbackMarker)
 * 等级: L1=1, L2=1+3, L3=1+2+3
 */
@Slf4j
@Component
public class ZyDiagnosisOrchestrator {

    private final ReportAgentBuilder agentBuilder;
    private final ObjectMapper objectMapper;
    private static final Duration AGENT_TIMEOUT = Duration.ofSeconds(45);
    private static final String FALLBACK_RATIONALITY = "志愿合理性分析暂不可用。";
    private static final String FALLBACK_EMPLOYMENT  = "就业市场分析暂不可用。";
    private static final String FALLBACK_RECOMMEND   = "录取趋势与总结暂不可用。";

    public ZyDiagnosisOrchestrator(ReportAgentBuilder agentBuilder, ObjectMapper objectMapper) {
        this.agentBuilder = agentBuilder;
        this.objectMapper = objectMapper;
    }

    /**
     * @return 序列化后的完整 ai map JSON 字符串 (含 meta + fallback + 12字段)
     */
    public Mono<String> analyze(Long userId, Long studentId, int level,
                                 Map<String, Object> dataContext, String province, String batch) {
        log.info("[ZyDiagnosis] 开始分析: userId={}, studentId={}, level={}", userId, studentId, level);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> aspList;
        Object raw = dataContext.get("aspirations");
        if (raw instanceof List) {
            aspList = (List<Map<String, Object>>) raw;
        } else {
            aspList = Collections.emptyList();
        }
        if (aspList.isEmpty()) {
            return Mono.error(new ApiException(
                    ErrorCode.ASPIRATION_EMPTY.getCode(), "志愿表为空，请先填报志愿再生成分析报告"));
        }

        Map<String, Object> ai = new LinkedHashMap<>();
        Map<String, String> meta = new LinkedHashMap<>();
        Map<String, String> fallback = new LinkedHashMap<>();

        String sessionPrefix = "zy_" + studentId + "_" + System.currentTimeMillis() + "_";

        boolean needRationality = level >= 1;
        boolean needRecommend   = level >= 2;
        boolean needEmployment  = level >= 3;

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a1 = Mono.fromRunnable(() -> {
            if (!needRationality) { meta.put("rationality", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyRationality(province, batch);
                String prompt = buildRationalityPrompt(dataContext, aspList);
                Msg result = invokeAgent(agent, prompt, userId, sessionPrefix + "r1");
                ZyRationalityOutput out = parseOutput(result, ZyRationalityOutput.class);
                ai.put("overallEvaluation", out.overallEvaluation());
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
                log.warn("[ZyDiagnosis] 1合理性诊断降级: {}", e.getMessage());
                meta.put("rationality", "FALLBACK");
                fallback.put("rationality", FALLBACK_RATIONALITY);
            }
        }).subscribeOn(Schedulers.boundedElastic());

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a2 = Mono.fromRunnable(() -> {
            if (!needEmployment) { meta.put("employment", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyEmployment();
                String prompt = buildEmploymentPrompt(dataContext);
                Msg result = invokeAgent(agent, prompt, userId, sessionPrefix + "e2");
                ZyEmploymentOutput out = parseOutput(result, ZyEmploymentOutput.class);
                ai.put("majorEmploymentAnalysis", out.majorEmploymentAnalysis());
                ai.put("employmentTrend", out.employmentTrend());
                meta.put("employment", "OK");
                log.info("[ZyDiagnosis] 2就业市场完成");
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 2就业市场降级: {}", e.getMessage());
                meta.put("employment", "FALLBACK");
                fallback.put("employment", FALLBACK_EMPLOYMENT);
            }
        }).subscribeOn(Schedulers.boundedElastic());

        @SuppressWarnings({"rawtypes","unchecked"})
        Mono a3 = Mono.fromRunnable(() -> {
            if (!needRecommend) { meta.put("recommend", "SKIPPED"); return; }
            try {
                ReActAgent agent = agentBuilder.buildZyRecommend(province);
                String prompt = buildRecommendPrompt(dataContext, aspList, ai, meta);
                Msg result = invokeAgent(agent, prompt, userId, sessionPrefix + "r3");
                ZyRecommendOutput out = parseOutput(result, ZyRecommendOutput.class);
                if (!validateRecommendation(out.recommendedVolunteer(), aspList)) {
                    throw new RuntimeException("推荐院校不在志愿表中");
                }
                if (out.recommendationSet() != null) {
                    if (!validateRecommendation(out.recommendationSet().rush(), aspList)
                        || !validateRecommendation(out.recommendationSet().steady(), aspList)
                        || !validateRecommendation(out.recommendationSet().safety(), aspList)) {
                        log.warn("[ZyDiagnosis] 推荐志愿含非志愿表院校，已降级处理");
                        ai.put("recommendationSet", Map.of());
                    }
                }
                ai.put("admissionTrendList", out.admissionTrendList() != null ? out.admissionTrendList() : java.util.Collections.emptyList());
                ai.put("recommendedVolunteer", out.recommendedVolunteer() != null ? out.recommendedVolunteer() : java.util.Collections.emptyMap());
                if (out.recommendationSet() != null) {
                    ai.put("recommendationSet", out.recommendationSet());
                }
                // Normalize suggestions to String (AI may return array)
                ZyRecommendOutput.ConclusionAdvice ca = out.conclusionAdvice();
                if (ca != null && ca.getSuggestionsText() != null) {
                    ai.put("conclusionAdvice", Map.of(
                        "overallSummary", ca.overallSummary() != null ? ca.overallSummary() : "",
                        "suggestions", ca.getSuggestionsText()
                    ));
                } else {
                    ai.put("conclusionAdvice", Map.of("overallSummary", "", "suggestions", ""));
                }
                meta.put("recommend", "OK");
                log.info("[ZyDiagnosis] 3推荐总结完成");
            } catch (Exception e) {
                log.warn("[ZyDiagnosis] 3推荐总结降级: {}", e.getMessage());
                meta.put("recommend", "FALLBACK");
                fallback.put("recommend", FALLBACK_RECOMMEND);
                ai.remove("admissionTrendList");
                ai.remove("recommendedVolunteer");
                ai.remove("conclusionAdvice");
            }
        }).subscribeOn(Schedulers.boundedElastic());

        return Mono.when(a1, a2).then(a3)
            .then(Mono.fromCallable(() -> buildFinalAiMap(dataContext, ai, meta, fallback)));
    }

    private Msg invokeAgent(ReActAgent agent, String prompt, Long userId, String sessionId) {
        return agent.call(List.of(new UserMessage(prompt)),
                RuntimeContextFactory.create(String.valueOf(userId), sessionId))
            .timeout(AGENT_TIMEOUT)
            .onErrorResume(e -> {
                log.warn("[ZyDiagnosis] Agent调用超时/失败: sessionId={}, error={}", sessionId, e.getMessage());
                return null;
            })
            .block();
    }

    @SuppressWarnings("unchecked")
    private <T> T parseOutput(Msg result, Class<T> clazz) throws Exception {
        if (result == null || result.getTextContent() == null) {
            throw new RuntimeException("Agent返回空");
        }
        String content = result.getTextContent().trim();
        log.info("[ZyDiagnosis] Agent原始输出: {}", content.length() > 500 ? content.substring(0, 500) + "..." : content);
        // 剥离 markdown 代码块包裹 (```json ... ```)
        content = stripMarkdownFence(content);
        // 清理 JSON 中的非法控制字符 (DeepSeek 有时在字符串值中插入裸换行)
        content = sanitizeJsonContent(content);
        try {
            return objectMapper.readValue(content, clazz);
        } catch (Exception e) {
            log.warn("[ZyDiagnosis] JSON解析失败, 尝试手动提取overallEvaluation: {}", e.getMessage());
            // 尝试从 raw JSON 手动提取 overallEvaluation
            String evalText = extractField(content, "overallEvaluation");
            if (evalText != null) {
                @SuppressWarnings("unchecked")
                T parsed = (T) new ZyRationalityOutput(evalText, java.util.Collections.emptyMap(),
                    java.util.Collections.emptyMap(), java.util.Collections.emptyMap());
                return parsed;
            }
            int start = content.indexOf("{");
            int end = content.lastIndexOf("}") + 1;
            if (start >= 0 && end > start) {
                String extracted = content.substring(start, end);
                try {
                    return objectMapper.readValue(extracted, clazz);
                } catch (Exception e2) {
                    log.warn("[ZyDiagnosis] 二次解析失败, 使用空fallback: {}", e2.getMessage());
                    return objectMapper.readValue("{}", clazz);
                }
            }
            log.warn("[ZyDiagnosis] 无法提取JSON, 使用空fallback");
            return objectMapper.readValue("{}", clazz);
        }
    }

    /** 从 raw JSON 手动提取指定字段的字符串值 */
    private String extractField(String json, String fieldName) {
        String key = "\"" + fieldName + "\":\"";
        int start = json.indexOf(key);
        if (start < 0) return null;
        start += key.length();
        StringBuilder sb = new StringBuilder();
        boolean inEscape = false;
        for (int i = start; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (inEscape) {
                sb.append(ch);
                inEscape = false;
            } else if (ch == '\\') {
                inEscape = true;
            } else if (ch == '"') {
                return sb.toString();
            } else {
                sb.append(ch);
            }
        }
        return null;
    }

    /** 剥离 AI 输出中的 markdown 代码块 (```json ... ``` 或 ``` ... ```) */
    private String stripMarkdownFence(String content) {
        content = content.replaceAll("^```(?:json)?\\s*\\n?", "");
        content = content.replaceAll("\\n?\\s*```\\s*$", "");
        return content.trim();
    }

    /** 清理 JSON 中的非法控制字符，防止 Jackson 解析失败 (仅处理字符串内部) */
    private String sanitizeJsonContent(String content) {
        StringBuilder sb = new StringBuilder();
        boolean inString = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"' && (i == 0 || content.charAt(i - 1) != '\\')) {
                inString = !inString;
                sb.append(ch);
            } else if (inString && ch == '\\' && i + 1 < content.length()) {
                char next = content.charAt(i + 1);
                if (next == '"' || next == '\\' || next == '/' || next == 'b'
                    || next == 'f' || next == 'n' || next == 'r' || next == 't' || next == 'u') {
                    sb.append(ch).append(next);
                    i++;
                } else {
                    sb.append('\\').append('\\');
                }
            } else if (inString && Character.isISOControl(ch) && ch != 32) {
                if (ch == '\n') sb.append("\\n");
                else if (ch == '\r') sb.append("\\r");
                else if (ch == '\t') sb.append("\\t");
                else sb.append(String.format("\\u%04x", (int) ch));
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private boolean validateRecommendation(ZyRecommendOutput.RecommendedVolunteer rec,
                                            List<Map<String, Object>> aspList) {
        if (rec == null || rec.universityName() == null) return true;
        return aspList.stream()
            .anyMatch(a -> rec.universityName().equals(a.get("universityName")));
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
        sb.append("\n请生成合理性诊断JSON。");
        return sb.toString();
    }

    private String buildEmploymentPrompt(Map<String, Object> ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 专业列表\n```json\n").append(toJson(ctx.getOrDefault("majorList", "数据缺失"))).append("\n```\n");
        // 新增: 薪酬数据注入 (数据服务提供, AI 只做文本分析引用)
        Object salaryData = ctx.get("salaryTrendList");
        if (salaryData != null) {
            sb.append("\n## 薪酬趋势数据(引用)\n```json\n").append(toJson(salaryData)).append("\n```\n");
        }
        Object empData = ctx.get("employmentByMajor");
        if (empData != null) {
            sb.append("\n## 就业指标数据(引用)\n```json\n").append(toJson(empData)).append("\n```\n");
        }
        sb.append("\n请生成就业市场分析JSON。");
        return sb.toString();
    }

    private String buildRecommendPrompt(Map<String, Object> ctx, List<Map<String, Object>> aspList,
                                         Map<String, Object> ai, Map<String, String> meta) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n").append(serializeAspirations(aspList));
        // 新增: 专业历年录取数据注入 (数据服务 major_admission_history)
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
        sb.append("\n请生成推荐与总结JSON。必要时使用 query_university_info 查询院校录取位次。");
        return sb.toString();
    }

    private String serializeAspirations(List<Map<String, Object>> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Map<String, Object> a = list.get(i);
            sb.append(i + 1).append("|")
              .append(a.getOrDefault("universityName","")).append("|")
              .append(a.getOrDefault("universityCode","")).append("|")
              .append(a.getOrDefault("cwbType","")).append("|")
              .append(a.getOrDefault("majors","")).append("|")
              .append(a.getOrDefault("isAdjust","")).append("\n");
        }
        return sb.toString();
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
                result.put(key, entry.getValue());
            }
            return result;
        }
        if (obj instanceof List list) {
            Map<String, Object> result = new java.util.LinkedHashMap<>();
            for (Object item : list) {
                if (item instanceof Map<?,?> m) {
                    Object labelObj = m.get("keyword");
                    if (labelObj == null) labelObj = m.get("label");
                    if (labelObj == null) labelObj = m.get("field");
                    if (labelObj == null) labelObj = m.get("name");
                    Object val = m.get("detail");
                    if (val == null) val = m.get("result");
                    if (val == null) val = m.get("value");
                    if (labelObj != null && val != null) {
                        String label = labelObj.toString();
                        String englishKey = RATIONALITY_KEY_MAP.getOrDefault(label, label);
                        String text = val.toString();
                        // Normalize: AI uses "关键词。说明" format; isOk expects "关键词，说明"
                        text = text.replaceFirst("。", "，");
                        // Ensure keyword prefix matches: AI keyword is the expected positive keyword
                        if (!text.startsWith(label)) {
                            text = label + "，" + text;
                        }
                        result.put(englishKey, text);
                    }
                }
            }
            return result.isEmpty() ? Map.of() : result;
        }
        return Map.of();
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
            if ("OK".equals(meta.get("employment"))) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> salaryList = (List<Map<String, Object>>) dataContext.get("salaryTrendList");
                if (salaryList != null && !salaryList.isEmpty()) {
                    String chart = com.fkw.reportengine.render.ChartRenderer.renderSalaryTrend(salaryList);
                    if (chart != null) ai.put("chart_salary_png", chart);
                }
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> empByMajor = (List<Map<String, Object>>) dataContext.get("employmentByMajor");
                if (empByMajor != null && !empByMajor.isEmpty()) {
                    String chart = com.fkw.reportengine.render.ChartRenderer.renderEmploymentTrend(empByMajor);
                    if (chart != null) ai.put("chart_employment_png", chart);
                }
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
}
