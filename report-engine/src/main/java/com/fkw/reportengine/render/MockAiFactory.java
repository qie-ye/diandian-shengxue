package com.fkw.reportengine.render;

import com.fkw.reportengine.appscope.agent.AgentConfig;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mock AI 数据工厂 — 试渲染 / 自动冒烟共用（与真实编排器输出对齐）。
 *
 * <p><b>新链路</b>（有 agent_config，走 GenericAgentOrchestrator）：
 * ai map 含各 agent 的 outputKey → 占位正文；ai.meta = 空 List（与编排器 meta 结构一致）。
 *
 * <p><b>旧链路</b>（无 agent_config，zhiyuan_* 走 ZyDiagnosisOrchestrator）：
 * 注入 ZyDiagnosisOrchestrator 输出的完整键（overallEvaluation/batchInfo/scoreRankAnalysis/
 * employmentTrend/majorEmploymentAnalysis/admissionTrendList/... ）+ ai.meta Map
 * （rationality/employment/recommend/overall），保证模板板块完整渲染。
 */
@Component
public class MockAiFactory {

    /**
     * 生成 mock ai map。
     *
     * @param templateCode    模板编码（用于判断旧/新链路）
     * @param agentConfigJson 模板 agent_config（可为 null）
     * @return 与真实编排器输出结构对齐的 mock ai
     */
    public Map<String, Object> build(String templateCode, String agentConfigJson) {
        boolean legacyZy = templateCode != null && templateCode.startsWith("zhiyuan_")
                && (agentConfigJson == null || agentConfigJson.isBlank());
        if (legacyZy) {
            return buildZyAi();
        }
        return buildGenericAi(agentConfigJson);
    }

    /** 新链路：outputKey 占位正文 + 空 List meta */
    private Map<String, Object> buildGenericAi(String agentConfigJson) {
        Map<String, Object> ai = new LinkedHashMap<>();
        AgentConfig cfg = AgentConfig.fromJson(agentConfigJson);
        if (cfg != null) {
            for (var spec : cfg.getAgents()) {
                ai.put(spec.getOutputKey(), "【mock】" + spec.getAgentCode() + " 输出内容");
            }
        }
        ai.put("meta", List.of());
        return ai;
    }

    /** 旧链路（ZyDiagnosisOrchestrator 输出结构） */
    private Map<String, Object> buildZyAi() {
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("overallEvaluation", "【mock】志愿表整体结构合理，冲稳保梯度分布较均衡，整体质量良好。");
        ai.put("rationalityCheck", Map.of(
                "overallEvaluation", "【mock】合理性检查通过",
                "rationalityCheck", List.of(
                        Map.of("keyword", "subjectMatch", "detail", "选科与专业要求匹配"),
                        Map.of("keyword", "tierReasonable", "detail", "冲稳保梯度合理"),
                        Map.of("keyword", "lackSafeVolunteer", "detail", "保底志愿充足"),
                        Map.of("keyword", "noAdjustmentSelected", "detail", "已勾选服从调剂"),
                        Map.of("keyword", "majorFocused", "detail", "专业方向聚焦"))));
        ai.put("batchInfo", Map.of("suggestion", "【mock】当前批次为本科批，建议合理布局冲稳保志愿。"));
        ai.put("scoreRankAnalysis", Map.of(
                "levelEvaluation", "【mock】考生成绩处于本科线上游水平",
                "defeatedRate", "85%"));
        ai.put("majorEmploymentAnalysis", "【mock】计算机类专业就业前景良好，起薪水平较高。");
        ai.put("employmentTrend", Map.of("overallTrend", "【mock】整体就业趋势稳中有升"));
        ai.put("majorInsights", List.of(Map.of(
                "majorName", "计算机类",
                "visionText", "【mock】视力无特殊要求",
                "bodyText", "【mock】体能无特殊要求",
                "intentText", "【mock】兴趣匹配良好",
                "evalText", "【mock】适合报考")));
        ai.put("admissionTrendList", List.of());
        ai.put("recommendedVolunteer", Map.of(
                "volunteerCode", "A6", "universityName", "示例大学",
                "majorName", "计算机类", "admissionRate", 0.75, "comment", "【mock】稳妥推荐"));
        ai.put("recommendationSet", Map.of(
                "rush", Map.of("volunteerCode", "A3", "universityName", "示例大学", "majorName", "计算机类", "admissionRate", 0.4, "comment", "冲刺"),
                "steady", Map.of("volunteerCode", "A6", "universityName", "示例大学", "majorName", "计算机类", "admissionRate", 0.75, "comment", "稳妥"),
                "safety", Map.of("volunteerCode", "B2", "universityName", "示例大学", "majorName", "软件工程", "admissionRate", 0.95, "comment", "保底")));
        ai.put("conclusionAdvice", Map.of(
                "overallSummary", "【mock】志愿表整体质量良好，建议保持当前梯度结构",
                "suggestions", List.of("适当增加保底志愿", "关注专业调剂政策")));
        ai.put("recommendMajors", Map.of(
                "majors", List.of(Map.of(
                        "name", "计算机类",
                        "employmentRate", "92%",
                        "avgSalary", 96000,
                        "reason", "【mock】就业前景好"))));
        ai.put("chart_salary_png", "data:image/png;base64,mock-salary");
        ai.put("chart_employment_png", "data:image/png;base64,mock-employment");
        // meta Map（旧链路结构）
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("rationality", "OK");
        meta.put("employment", "OK");
        meta.put("recommend", "OK");
        meta.put("overall", "OK");
        ai.put("meta", meta);
        return ai;
    }
}
