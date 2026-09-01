package com.fkw.reportengine.appscope.orchestrator;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.client.DataAssetClient;
import com.fkw.reportengine.appscope.builder.ReportAgentBuilder;
import com.fkw.reportengine.appscope.output.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import reactor.core.publisher.Mono;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * ZyDiagnosisOrchestrator 降级矩阵单测
 *
 * 覆盖 15 种降级场景: L1/L2/L3 × {全成, ①挂, ②挂, ③挂, 全挂}
 * + 事实校验 + 空志愿表快速失败
 */
class ZyDiagnosisOrchestratorTest {

    private ReportAgentBuilder agentBuilder;
    private ObjectMapper objectMapper;
    private ZyDiagnosisOrchestrator orchestrator;

    private Map<String, Object> mockStudent;
    private List<Map<String, Object>> mockAspirations;

    @BeforeEach
    void setUp() {
        agentBuilder = mock(ReportAgentBuilder.class);
        objectMapper = new ObjectMapper();
        orchestrator = new ZyDiagnosisOrchestrator(agentBuilder, mock(DataAssetClient.class));

        mockStudent = new LinkedHashMap<>();
        mockStudent.put("name", "李华");
        mockStudent.put("totalScore", 600);
        mockStudent.put("rank", 25000);

        mockAspirations = new ArrayList<>();
        mockAspirations.add(Map.of("universityName", "深圳大学", "universityCode", "201", "cwbType", "稳", "majors", "计算机科学与技术", "isAdjust", true));
        mockAspirations.add(Map.of("universityName", "中山大学", "universityCode", "101", "cwbType", "冲", "majors", "计算机类", "isAdjust", true));
        mockAspirations.add(Map.of("universityName", "华南理工大学", "universityCode", "102", "cwbType", "冲", "majors", "自动化", "isAdjust", true));
    }

    private Map<String, Object> buildDataContext() {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("student", mockStudent);
        ctx.put("aspirations", mockAspirations);
        ctx.put("province", "广东");
        ctx.put("batch", "本科批");
        ctx.put("subjectType", "物理类");
        return ctx;
    }

    private ReActAgent mockAgentWithOutput(Object output) {
        ReActAgent agent = mock(ReActAgent.class);
        Msg msg = mock(Msg.class);
        try {
            when(msg.getTextContent()).thenReturn(objectMapper.writeValueAsString(output));
        } catch (Exception e) {
            when(msg.getTextContent()).thenReturn("{}");
        }
        doReturn(Mono.just(msg)).when(agent).call(Mockito.<List<Msg>>any(), any(RuntimeContext.class));
        return agent;
    }

    private ReActAgent mockAgentWithFailure() {
        ReActAgent agent = mock(ReActAgent.class);
        doReturn(Mono.error(new RuntimeException("LLM 调用失败"))).when(agent).call(Mockito.<List<Msg>>any(), any(RuntimeContext.class));
        return agent;
    }

    // ============ 志愿表取数源：aspirationList.aspirations 优先 ============

    /**
     * 线上 E1 的 dataContext 只有 aspirationList（真志愿表，志愿组级）+ majorHistory（专业展开扁平列表，
     * 无 majorGroupCode）。修复前 AI 读 majorHistory：同院校多专业组被合并、无录取史组缺失 → 志愿数偏小，
     * 与省份配额/小程序志愿表冲突。修复后应按 aspirationList 的志愿组计数。
     */
    @Test
    void aspirations_ReadsAspirationListFirst_GroupCountCorrect() {
        // 3 个志愿组：深圳大学两组（majorGroupCode 01/02）+ 中山大学一组，每组 2 个专业 = 6 个专业
        List<Map<String, Object>> groups = List.of(
            Map.of("universityName", "深圳大学", "majorGroupCode", "01", "cwbType", "CHONG", "isAdjust", true,
                "majors", List.of(Map.of("majorName", "计算机类"), Map.of("majorName", "软件工程"))),
            Map.of("universityName", "深圳大学", "majorGroupCode", "02", "cwbType", "WEN", "isAdjust", true,
                "majors", List.of(Map.of("majorName", "自动化"), Map.of("majorName", "机械设计"))),
            Map.of("universityName", "中山大学", "majorGroupCode", "01", "cwbType", "BAO", "isAdjust", true,
                "majors", List.of(Map.of("majorName", "临床医学"), Map.of("majorName", "口腔医学")))
        );
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("student", mockStudent);
        ctx.put("aspirationList", Map.of("aspirations", groups));
        // 干扰源：majorHistory 专业展开扁平列表（若误读此源，深圳大学两组会被合并为 1 组）
        ctx.put("majorHistory", Map.of("majors", List.of(
            Map.of("collegeName", "深圳大学", "majorName", "计算机类"),
            Map.of("collegeName", "深圳大学", "majorName", "软件工程"),
            Map.of("collegeName", "深圳大学", "majorName", "自动化"),
            Map.of("collegeName", "中山大学", "majorName", "临床医学"))));
        ctx.put("province", "广东");
        ctx.put("batch", "本科批");
        ctx.put("subjectType", "物理类");

        // a1 mock：记录注入的 prompt 文本，并返回正常输出
        ReActAgent rationalityAgent = mock(ReActAgent.class);
        Msg outMsg = mock(Msg.class);
        try {
            when(outMsg.getTextContent()).thenReturn(objectMapper.writeValueAsString(buildRationalityOutput()));
        } catch (Exception e) {
            when(outMsg.getTextContent()).thenReturn("{}");
        }
        List<String> prompts = new ArrayList<>();
        doAnswer(inv -> {
            for (Msg m : inv.<List<Msg>>getArgument(0)) {
                prompts.add(m.getTextContent());
            }
            return Mono.just(outMsg);
        }).when(rationalityAgent).call(Mockito.<List<Msg>>any(), any(RuntimeContext.class));
        doReturn(rationalityAgent).when(agentBuilder).buildZyRationality(any(), any());

        var result = orchestrator.analyze("task-asp-list", 1L, 100L, 1, ctx, "广东", "本科批").block();
        assertNotNull(result, "aspirationList 有数据时不应报 ASPIRATION_EMPTY");

        // 校验注入 a1 的 prompt：志愿组/专业计数来自 aspirationList 而非 majorHistory
        String prompt = String.join("\n", prompts);
        assertFalse(prompt.isBlank(), "a1 prompt 应被捕获");
        assertTrue(prompt.contains("共 3 个志愿"), "应按 aspirationList 志愿组计数(3 组)，实际: " + prompt.substring(0, Math.min(200, prompt.length())));
        assertTrue(prompt.contains("内含 6 个专业"), "专业总数应为 6，实际 prompt 未含该计数");
        assertTrue(prompt.contains("深圳大学"), "prompt 应含志愿组院校");
    }

    // ============ AI 兜底薪酬失真拦截（专科分层区间） ============

    /**
     * 专科批次下，AI 兜底估算的应届起薪 10.7 万（学前教育）超出专科上限 8 万 → 拒绝注入（模板显示暂无）；
     * 合理值（软件技术 6.5 万）正常注入。数据服务原值不经该校验（注入侧仅覆盖缺失字段）。
     */
    @Test
    void employmentFallback_ImplausibleZhuankeSalary_Rejected() {
        Map<String, Object> ctx = buildDataContext();
        ctx.put("batch", "专科批");
        Map<String, Object> major1 = new LinkedHashMap<>();
        major1.put("majorName", "学前教育");
        Map<String, Object> major2 = new LinkedHashMap<>();
        major2.put("majorName", "软件技术");
        Map<String, Object> recommendMajors = new LinkedHashMap<>();
        recommendMajors.put("majors", List.of(major1, major2));
        ctx.put("recommendMajors", recommendMajors);

        ZyEmploymentOutput emp = new ZyEmploymentOutput(
            "专科专业就业分析",
            new ZyEmploymentOutput.EmploymentTrend("整体稳定"),
            List.of(), List.of(),
            List.of(
                // 失真值：应届 10.7 万 / 3年 15 万 / 5年 22 万，均超专科上限
                new ZyEmploymentOutput.EmploymentFallback("学前教育", "90%", "+2%", 107000.0, 150000.0, 220000.0),
                // 合理值：应届 6.5 万 / 3年 9.5 万 / 5年 13 万
                new ZyEmploymentOutput.EmploymentFallback("软件技术", "92%", "+3%", 65000.0, 95000.0, 130000.0)));

        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(emp)).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-salary", 1L, 100L, 3, ctx, "湖北", "专科批").block();
        assertNotNull(result);

        // 失真值拦截：学前教育三个薪资字段均不得注入
        assertTrue(major1.get("avgSalary") == null || ((Number) major1.get("avgSalary")).doubleValue() == 0,
                "失真起薪(10.7万)应被拦截, 实际: " + major1.get("avgSalary"));
        assertTrue(major1.get("avgThreeSalary") == null, "失真三年薪资应被拦截");
        assertTrue(major1.get("avgFiveSalary") == null, "失真五年薪资应被拦截");
        // 就业率/增长率非薪资字段，仍正常注入
        assertEquals("90%", major1.get("employmentRate"));
        // 就业率/增长率 AI 兜底注入 → 该专业置 employmentAiGenerated（模板区块7 渲染"（AI估算）"角标，V118）
        assertEquals(Boolean.TRUE, major1.get("employmentAiGenerated"));
        assertEquals(Boolean.TRUE, major2.get("employmentAiGenerated"));

        // 合理值正常注入
        assertEquals(65000.0, ((Number) major2.get("avgSalary")).doubleValue());
        assertEquals(95000.0, ((Number) major2.get("avgThreeSalary")).doubleValue());
        assertEquals(130000.0, ((Number) major2.get("avgFiveSalary")).doubleValue());
        // 薪酬含 AI 估算值 → salaryAiGenerated 置位（模板 V117 薪酬来源声明条件化依赖此标记）
        assertEquals(Boolean.TRUE, recommendMajors.get("salaryAiGenerated"));
    }

    // ============ 空志愿表快速失败 ============

    @Test
    void shouldFailFastWhenAspirationsEmpty() {
        Map<String, Object> ctx = buildDataContext();
        ctx.put("aspirations", Collections.emptyList());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, ctx, "广东", "本科批");

        assertThrows(ApiException.class, () -> result.block());
        try {
            result.block();
        } catch (ApiException e) {
            assertEquals(ErrorCode.ASPIRATION_EMPTY.getCode(), e.getCode());
        }
    }

    // ============ L1 (仅 Agent①) ============

    @Test
    void l1_allSuccess() {
        ZyRationalityOutput rc = buildRationalityOutput();
        doReturn(mockAgentWithOutput(rc)).when(agentBuilder).buildZyRationality(any(), any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,1, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        // 当前编排器三个Agent始终执行（无按等级跳过）：recommend 未mock → FALLBACK
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        // employment FALLBACK → overall 非全OK
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l1_agent1Fails() {
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRationality(any(), any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,1, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("FALLBACK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        // 当前编排器三个Agent始终执行：recommend 未mock → FALLBACK（非 SKIPPED）
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertEquals("ALL_FAILED", getMeta(ai, "overall"));
        assertTrue(ai.containsKey("fallback"));
    }

    // ============ L2 (Agent①+③) ============

    @Test
    void l2_allSuccess() {
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        assertEquals("OK", getMeta(ai, "recommend"));
        // employment 未mock → FALLBACK，overall 非全OK
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l2_agent1Fails_agent3Ok() {
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("FALLBACK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        assertEquals("OK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l2_agent1Ok_agent3Fails() {
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l2_allFail() {
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("ALL_FAILED", getMeta(ai, "overall"));
    }

    // ============ L3 (Agent①+②+③) ============

    @Test
    void l3_allSuccess() {
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildEmploymentOutput())).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("OK", getMeta(ai, "employment"));
        assertEquals("OK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l3_agent1Fails() {
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildEmploymentOutput())).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("FALLBACK", getMeta(ai, "rationality"));
        assertEquals("OK", getMeta(ai, "employment"));
        assertEquals("OK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l3_agent2Fails() {
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("FALLBACK", getMeta(ai, "employment"));
        assertEquals("OK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l3_agent3Fails() {
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildEmploymentOutput())).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        assertEquals("OK", getMeta(ai, "employment"));
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertEquals("PARTIAL", getMeta(ai, "overall"));
    }

    @Test
    void l3_allFail() {
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("ALL_FAILED", getMeta(ai, "overall"));
    }

    // ============ 事实校验: 推荐院校不在志愿表 ============

    @Test
    void recommendedNotInList_WholeRecommendFallsBack() {
        // V0 第三刀：推荐院校不在志愿表 → 校验不通过 → 整体 FALLBACK（不再静默丢弃单条并保留结论）
        ZyRecommendOutput badRec = new ZyRecommendOutput(
            List.of(),
            new ZyRecommendOutput.RecommendedVolunteer("999", "北京大学", "计算机", 0.8, "评论"),
            null,
            new ZyRecommendOutput.ConclusionAdvice("总结", "建议"),
            null, List.of(), List.of(),
            List.of(new ZyRecommendOutput.AbandonedReason("中山大学", "位次差距过大"))
        );

        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(badRec)).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        // 推荐院校"北京大学"不在志愿表 → 整个推荐降级走 fallback-card，结论不保留（破除静默剔除）
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertFalse(ai.containsKey("recommendedVolunteer"));
        assertFalse(ai.containsKey("conclusionAdvice"));
        assertFalse(ai.containsKey("recommendationSet"));
        assertTrue(ai.containsKey("fallback"));
    }

    @Test
    void recommend_InvalidTierEntry_WholeRecommendFallsBack() {
        // V0 第三刀：档位与录取概率矛盾（0.72 不应归"冲"）→ 校验不通过 → 整体 FALLBACK（不再静默剔除非法条目）
        ZyRecommendOutput rec = new ZyRecommendOutput(
            List.of(),
            new ZyRecommendOutput.RecommendedVolunteer("201", "深圳大学", "计算机科学与技术", 0.72, "性价比高"),
            new ZyRecommendOutput.RecommendationSet(
                new ZyRecommendOutput.RecommendedVolunteer("201", "深圳大学", "计算机科学与技术", 0.72, "稳"),
                new ZyRecommendOutput.RecommendedVolunteer("101", "中山大学", "计算机类", 0.5, "稳"),
                null),
            new ZyRecommendOutput.ConclusionAdvice("填报策略合理", "保持梯度"),
            null, List.of(), List.of(),
            List.of(new ZyRecommendOutput.AbandonedReason("华南理工大学", "就业面窄"))
        );

        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(rec)).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "rationality"));
        // rush 档位 0.72 与录取概率矛盾 → 整个推荐降级，非法条目不再被静默剔除
        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertFalse(ai.containsKey("recommendationSet"));
        assertFalse(ai.containsKey("recommendedVolunteer"));
        assertTrue(ai.containsKey("fallback"));
    }

    @Test
    void recommend_EmptyOutput_FallsBack() {
        // 空总结 + 无任何推荐 → 不再"假 OK"渲染空卡片，应整体 FALLBACK 走 fallback-card
        ZyRecommendOutput empty = new ZyRecommendOutput(
            List.of(), null, null,
            new ZyRecommendOutput.ConclusionAdvice("", null),
            null, List.of(), List.of(),
            List.of(new ZyRecommendOutput.AbandonedReason("中山大学", "位次差距过大"))
        );

        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(empty)).when(agentBuilder).buildZyRecommend(any());

        var result = orchestrator.analyze("task-test-1", 1L, 100L,2, buildDataContext(), "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("FALLBACK", getMeta(ai, "recommend"));
        assertFalse(ai.containsKey("conclusionAdvice"), "空总结不应写入，避免空卡片");
        assertTrue(ai.containsKey("fallback"));
    }

    // ============ 卡片5 专业解读契约（V38 新 key） ============

    @Test
    void majorInsight_WritesBothV38NewAndLegacyKeys() {
        ZyMajorInsightOutput out = new ZyMajorInsightOutput(List.of(
            new ZyMajorInsightOutput.MajorInsight("软件工程", "无色盲色弱门槛", "选科衔接良好", "本科即可就业", "匹配度高")));
        doReturn(mockAgentWithOutput(out)).when(agentBuilder).buildZyMajorInsight();
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        Map<String, Object> ctx = buildDataContext();
        ctx.put("recommendMajors", Map.of("majors", List.of(Map.of("majorName", "软件工程"))));

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, ctx, "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "majorInsight"));
        List<?> insights = (List<?>) ai.get("majorInsights");
        assertNotNull(insights);
        assertFalse(insights.isEmpty());
        Map<?, ?> m = (Map<?, ?>) insights.get(0);
        assertEquals("软件工程", m.get("majorName"));
        // V38 新 key 必须写入（新模板渲染依据）
        assertTrue(m.containsKey("thresholdText"));
        assertTrue(m.containsKey("subjectBridgeText"));
        assertTrue(m.containsKey("careerPathText"));
        assertTrue(m.containsKey("riskCheckText"));
        assertEquals("无色盲色弱门槛", m.get("thresholdText"));
        // 旧 key 兼容写入（线上库若 V38 未生效仍可渲染，契约不回归）
        assertTrue(m.containsKey("visionText"));
        assertTrue(m.containsKey("bodyText"));
        assertTrue(m.containsKey("intentText"));
        assertTrue(m.containsKey("evalText"));
        assertEquals("无色盲色弱门槛", m.get("visionText"));
    }

    @Test
    void majorInsight_AllFieldsNull_FallsBack() {
        // 模型返回 4 维度全空 → 无实质内容，应降级而非"假 OK"
        ZyMajorInsightOutput out = new ZyMajorInsightOutput(List.of(
            new ZyMajorInsightOutput.MajorInsight("软件工程", null, null, null, null)));
        doReturn(mockAgentWithOutput(out)).when(agentBuilder).buildZyMajorInsight();
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        Map<String, Object> ctx = buildDataContext();
        ctx.put("recommendMajors", Map.of("majors", List.of(Map.of("majorName", "软件工程"))));

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, ctx, "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("FALLBACK", getMeta(ai, "majorInsight"));
        // 设计意图（与 recommend 不同）：majorInsights 仍写入数据专业兜底保证卡片5 不空，meta 与渲染数据分离
        List<?> insights = (List<?>) ai.get("majorInsights");
        assertNotNull(insights, "AI 全空时仍应写入数据专业兜底，保证卡片5 不空");
        assertFalse(insights.isEmpty(), "兜底内容不应为空");
        Map<?, ?> m = (Map<?, ?>) insights.get(0);
        assertEquals("软件工程", m.get("majorName"), "兜底应以数据专业名为准");
    }

    @Test
    void majorInsight_BareArray_WrapsAndParses() {
        // 模型未按 {"majorInsights":[...]} 包裹，直接返回裸数组 [{...}] → 容错解析应包裹后正常出内容
        java.util.List<Map<String, Object>> bareArray = List.of(Map.of(
            "majorName", "软件工程",
            "thresholdText", "无色盲色弱门槛", "subjectBridgeText", "选科衔接良好",
            "careerPathText", "本科即可就业", "riskCheckText", "匹配度高"));
        doReturn(mockAgentWithOutput(bareArray)).when(agentBuilder).buildZyMajorInsight();
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithFailure()).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        Map<String, Object> ctx = buildDataContext();
        ctx.put("recommendMajors", Map.of("majors", List.of(Map.of("majorName", "软件工程"))));

        var result = orchestrator.analyze("task-test-1", 1L, 100L,3, ctx, "广东", "本科批").block();
        Map<String, Object> ai = parseResult(result);

        assertEquals("OK", getMeta(ai, "majorInsight"));
        List<?> insights = (List<?>) ai.get("majorInsights");
        assertNotNull(insights);
        assertFalse(insights.isEmpty());
        Map<?, ?> m = (Map<?, ?>) insights.get(0);
        assertEquals("软件工程", m.get("majorName"));
        assertEquals("无色盲色弱门槛", m.get("thresholdText"));
    }

    // ============ AI 阶段进度回调（"卡住生成"体感优化） ============

    @Test
    void aiPhaseProgressCallback_reportsAgentCompletionStages() {
        // 全部 4 个 Agent 成功 → 进度回调按 a1/a2/a2b/a3 顺序触发 65/72/78/80
        doReturn(mockAgentWithOutput(buildRationalityOutput())).when(agentBuilder).buildZyRationality(any(), any());
        doReturn(mockAgentWithOutput(buildEmploymentOutput())).when(agentBuilder).buildZyEmployment();
        doReturn(mockAgentWithOutput(new ZyMajorInsightOutput(List.of(
                new ZyMajorInsightOutput.MajorInsight("软件工程", "门槛", "衔接", "就业", "匹配")))))
                .when(agentBuilder).buildZyMajorInsight();
        doReturn(mockAgentWithOutput(buildRecommendOutput())).when(agentBuilder).buildZyRecommend(any());

        Map<String, Object> ctx = buildDataContext();
        // 可变形 recommendMajors：a2 成功后 applyEmploymentEnrichment 会向 majors 注入 jobs/industries/aiGenerated
        java.util.List<Map<String, Object>> majors = new ArrayList<>();
        majors.add(new LinkedHashMap<>(Map.of("majorName", "软件工程")));
        Map<String, Object> rm = new LinkedHashMap<>();
        rm.put("majors", majors);
        ctx.put("recommendMajors", rm);

        java.util.List<Integer> reported = new java.util.ArrayList<>();
        orchestrator.analyze("task-progress", 1L, 100L, 3, ctx, "广东", "本科批",
                reported::add).block();

        // a1/a2/a2b 并行，65/72/78 相互顺序不保证；80(a3) 必为最后一个
        assertEquals(List.of(65, 72, 78, 80).stream().sorted().toList(),
                new java.util.TreeSet<>(reported).stream().toList(),
                "进度回调应覆盖 a1/a2/a2b/a3 四个阶段点");
        assertEquals(Integer.valueOf(80), reported.get(reported.size() - 1), "a3 完成后应回调 80");

        // 无进度回调（null）路径不抛异常（兼容旧调用）
        String result = orchestrator.analyze("task-progress-null", 1L, 100L, 3, ctx, "广东", "本科批").block();
        assertNotNull(result);
    }

    // ============ 辅助方法 ============

    private ZyRationalityOutput buildRationalityOutput() {
        return new ZyRationalityOutput(
            "志愿表整体质量较好",
            Map.of(
                "subjectMatch", "匹配，选科覆盖",
                "tierReasonable", "合理，梯度清晰",
                "lackSafeVolunteer", "安全，保底充分",
                "noAdjustmentSelected", "已勾选，降低退档风险",
                "majorFocused", "聚焦，方向明确",
                "tooConcentratedRegion", "分散，地域分布",
                "detail", "详细分析"
            ),
            Map.of("suggestion", "建议保持梯度"),
            Map.of("levelEvaluation", "位次中上", "defeatedRate", "85%")
        );
    }

    private ZyEmploymentOutput buildEmploymentOutput() {
        return new ZyEmploymentOutput(
            "就业前景看好",
            new ZyEmploymentOutput.EmploymentTrend("整体向AI倾斜"),
            List.of(),
            List.of(),
            null
        );
    }

    private ZyRecommendOutput buildRecommendOutput() {
        return new ZyRecommendOutput(
            List.of(new ZyRecommendOutput.AdmissionTrend("深圳大学",
                List.of(new ZyRecommendOutput.RankTrend(2024, 22000), new ZyRecommendOutput.RankTrend(2023, 23500)),
                "呈上升趋势")),
            new ZyRecommendOutput.RecommendedVolunteer("201", "深圳大学", "计算机科学与技术", 0.72, "性价比高"),
            null,
            new ZyRecommendOutput.ConclusionAdvice("填报策略合理", "保持梯度;增加省外院校"),
            "A+",
            List.of(new ZyRecommendOutput.TitledText("梯度合理", "冲稳保比例恰当")),
            List.of(new ZyRecommendOutput.TitledText("勾选调剂", "降低退档风险")),
            List.of(new ZyRecommendOutput.AbandonedReason("中山大学", "位次差距过大"))
        );
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseResult(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            fail("结果不是合法 JSON: " + e.getMessage());
            return Collections.emptyMap();
        }
    }

    @SuppressWarnings("unchecked")
    private String getMeta(Map<String, Object> ai, String key) {
        Object meta = ai.get("meta");
        if (meta instanceof Map) {
            return String.valueOf(((Map<String, Object>) meta).get(key));
        }
        return null;
    }
}
