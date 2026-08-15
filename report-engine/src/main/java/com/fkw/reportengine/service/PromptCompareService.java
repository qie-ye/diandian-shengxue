package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.appscope.agent.ModelGateway;
import com.fkw.reportengine.appscope.agent.PromptResolver;
import com.fkw.reportengine.appscope.agent.ReportContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提示词对比服务 — 用"当前已发布版"与"草稿新提示词"分别调用大模型，返回两栏结果供运营对比。
 *
 * <p>对比口径：同一份 mock 上下文、同一全局约束；只替换 systemPrompt（正文）。
 * 每侧独立 try/catch，单侧失败不影响另一侧返回。
 */
@Slf4j
@Service
public class PromptCompareService {

    private final PromptResolver promptResolver;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 模型网关（可选：agentscope 未启用时对比返回错误而非崩溃） */
    @Autowired(required = false)
    private ModelGateway modelGateway;

    public PromptCompareService(PromptResolver promptResolver) {
        this.promptResolver = promptResolver;
    }

    /** 白名单键（与 GenericPromptAgent.WHITELIST_KEYS 一致，单一契约源） */
    private static final List<String> WHITELIST_KEYS = List.of(
            "student", "sxpg", "scores", "xkpt", "interest", "dysx", "profile", "xqzd");

    /**
     * 执行对比。
     *
     * @param agentCode     目标 agent（原提示词 = 当前发布版）
     * @param draftContent  草稿新提示词（sysPrompt 正文）
     * @param templateCode  可选：mock 上下文归属模板（仅用于模板名展示，可为空）
     * @return { agentCode, templateCode, original:{prompt,output,error}, modified:{...}, costMs }
     */
    public Map<String, Object> compare(String agentCode, String draftContent, String templateCode) {
        long start = System.currentTimeMillis();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("agentCode", agentCode);
        result.put("templateCode", templateCode);

        if (modelGateway == null) {
            result.put("error", "模型网关未配置（agentscope.enabled 或 api-key 缺失）");
            return result;
        }

        // 原提示词 = 当前发布版（含全局约束）；新提示词 = 草稿 + 同一全局约束
        PromptResolver.ResolvedPrompt resolved = promptResolver.resolve(agentCode);
        String originalPrompt = resolved.content();
        String constraints = promptResolver.globalConstraints();
        String modifiedPrompt = draftContent == null ? "" : draftContent + "\n\n" + constraints;

        // mock 上下文（同一份，保证可比）
        Map<String, Object> mockData = buildMockContext();
        ReportContext ctx = new ReportContext(1L, 1L, 1,
                templateCode != null ? templateCode : "compare", mockData);
        String userContent = serializeWhitelist(mockData);

        result.put("original", callSide(originalPrompt, userContent, ctx, "original", agentCode));
        result.put("modified", callSide(modifiedPrompt, userContent, ctx, "modified", agentCode));
        result.put("costMs", System.currentTimeMillis() - start);
        return result;
    }

    private Map<String, Object> callSide(String systemPrompt, String userContent,
                                         ReportContext ctx, String side, String agentCode) {
        Map<String, Object> sideResult = new LinkedHashMap<>();
        sideResult.put("prompt", systemPrompt);
        if (systemPrompt == null || systemPrompt.isBlank()) {
            sideResult.put("error", "提示词为空");
            return sideResult;
        }
        try {
            long s = System.currentTimeMillis();
            String output = modelGateway.call(systemPrompt, userContent, ctx);
            sideResult.put("output", output);
            sideResult.put("costMs", System.currentTimeMillis() - s);
        } catch (Exception e) {
            log.warn("[PromptCompare] {} 侧生成失败: agent={}, error={}", side, agentCode, e.getMessage());
            sideResult.put("output", "");
            sideResult.put("error", e.getMessage());
        }
        return sideResult;
    }

    /** 只序列化白名单键（student/sxpg/scores/...），与运行时注入防护一致 */
    private String serializeWhitelist(Map<String, Object> data) {
        Map<String, Object> whitelist = new LinkedHashMap<>();
        for (String key : WHITELIST_KEYS) {
            Object val = data.get(key);
            if (val != null) whitelist.put(key, val);
        }
        try {
            return objectMapper.writeValueAsString(whitelist);
        } catch (Exception e) {
            return "{}";
        }
    }

    private Map<String, Object> buildMockContext() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("student", Map.of(
                "name", "张同学", "enrollArea", "广东", "grade", "高二",
                "highSchoolName", "样例中学", "primarySubject", "物理",
                "secondarySubject", "化学,生物", "totalScore", 620,
                "classRank", 5, "gradeRank", 50, "gradeNumber", 800));
        data.put("scores", List.of(Map.of(
                "examName", "期中", "examDate", "2026-05-01", "totalScore", 610,
                "scores", List.of(Map.of("subjectName", "数学", "score", 120)))));
        data.put("sxpg", Map.of(
                "currentLevel", "L3", "currentLevelName", "主流211/双一流",
                "nextLevel", "L2", "nextLevelName", "中坚985/上游211",
                "defeatedProvincialPercent", 88.5, "recommendedSchools",
                List.of("华南理工大学", "暨南大学", "深圳大学")));
        data.put("xkpt", Map.of("recommendedCombination", "物化生", "majorCoverage", "98.5"));
        data.put("interest", Map.of("careerDream", "医生", "interestedSubjects", "数学,物理"));
        data.put("dysx", Map.of("recommendedPathway", "强基计划+综合评价"));
        data.put("profile", Map.of("hollandCode", "RI", "mbtiType", "INTJ", "careerDream", "科研"));
        data.put("xqzd", Map.of("advantagedSubjects", "数学、物理", "beatPeerPercent", "85%"));
        return data;
    }
}
