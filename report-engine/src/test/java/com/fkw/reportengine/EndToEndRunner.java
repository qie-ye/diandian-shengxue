package com.fkw.reportengine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.render.ChartRenderer;
import freemarker.cache.StringTemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.Template;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;

import java.io.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/**
 * 端到端 v2 数据流验证
 *
 * 模拟完整链路: 数据服务假数据 → 真实 DeepSeek API (3 Agent) → XChart 图表 → FreeMarker 渲染 → HTML
 * API Key 从环境变量或项目根 .env 读取（DEEPSEEK_API_KEY，不硬编码密钥）
 */
public class EndToEndRunner {

    private static final ObjectMapper om = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        String apiKey = loadApiKey();
        if (apiKey == null) {
            System.out.println("未配置 DEEPSEEK_API_KEY（环境变量或项目根 .env），请先配置后重试");
            return;
        }
        System.out.println("===== 端到端 v2 数据流验证 =====\n");

        // 1. 构造 dataContext (模拟数据服务提供的数据)
        Map<String, Object> dataContext = buildMockDataServiceData();
        System.out.println("1. dataContext 构造完成: " + dataContext.keySet());

        // 2. 调用真实 DeepSeek API (3 Agent)
        OpenAIChatModel model = OpenAIChatModel.builder()
            .apiKey(apiKey)
            .baseUrl("https://api.deepseek.com/v1")
            .modelName("deepseek-chat")
            .stream(false)
            .formatter(new DeepSeekFormatter())
            .build();

        Map<String, Object> ai = new LinkedHashMap<>();
        Map<String, String> meta = new LinkedHashMap<>();
        Map<String, String> fallback = new LinkedHashMap<>();

        System.out.println("\n2. 调用 Agent① 合理性诊断...");
        callAgent1(model, dataContext, ai, meta, fallback);
        System.out.println("   rationality=" + meta.get("rationality"));

        System.out.println("\n3. 调用 Agent② 就业市场...");
        callAgent2(model, dataContext, ai, meta, fallback);
        System.out.println("   employment=" + meta.get("employment"));

        System.out.println("\n4. 调用 Agent③ 推荐总结...");
        callAgent3(model, dataContext, ai, meta, fallback);
        System.out.println("   recommend=" + meta.get("recommend"));

        // 5. 计算 meta.overall
        boolean allOk = meta.values().stream().allMatch(v -> "OK".equals(v) || "SKIPPED".equals(v));
        boolean allFailed = meta.values().stream().filter(v -> !"SKIPPED".equals(v)).allMatch("FALLBACK"::equals);
        meta.put("overall", allFailed ? "ALL_FAILED" : allOk ? "OK" : "PARTIAL");
        ai.put("meta", meta);
        ai.put("fallback", fallback);
        System.out.println("\n5. meta.overall=" + meta.get("overall"));

        // 6. 生成 XChart 图表 (从 dataContext 数据)
        System.out.println("\n6. 生成 XChart 图表...");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> salaryList = (List<Map<String, Object>>) dataContext.get("salaryTrendList");
        if (salaryList != null && !salaryList.isEmpty()) {
            ai.put("chart_salary_png", ChartRenderer.renderSalaryTrend(salaryList));
            System.out.println("   chart_salary_png: " + (ai.get("chart_salary_png") != null ? "OK" : "FAIL"));
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> empByMajor = (List<Map<String, Object>>) dataContext.get("employmentByMajor");
        if (empByMajor != null && !empByMajor.isEmpty()) {
            ai.put("chart_employment_png", ChartRenderer.renderEmploymentTrend(empByMajor));
            System.out.println("   chart_employment_png: " + (ai.get("chart_employment_png") != null ? "OK" : "FAIL"));
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> admissionList = (List<Map<String, Object>>) dataContext.get("admissionTrendList");
        if (admissionList != null && !admissionList.isEmpty()) {
            ai.put("chart_admission_png", ChartRenderer.renderAdmissionTrend(admissionList));
            System.out.println("   chart_admission_png: " + (ai.get("chart_admission_png") != null ? "OK" : "FAIL"));
        }

        // 7. 渲染模板
        System.out.println("\n7. 渲染 V13 模板...");
        dataContext.put("ai", ai);
        dataContext.put("reportTitle", "志愿诊断报告");

        String template = loadTemplate();
        String html = renderTemplate(template, dataContext);
        Files.writeString(Path.of("e2e-report.html"), html);
        System.out.println("   HTML 已保存: e2e-report.html (" + html.length() + " chars)");

        System.out.println("\n===== 端到端验证完成 =====");
    }

    // API Key 从环境变量或项目根 .env 读取；未配置返回 null（调用方决定退出）
    static String loadApiKey() {
        String env = System.getenv("DEEPSEEK_API_KEY");
        if (env != null && !env.isBlank() && !env.startsWith("your-")) {
            return env.trim();
        }
        try {
            Path p = Path.of(".env");
            if (Files.exists(p)) {
                for (String line : Files.readAllLines(p)) {
                    line = line.trim();
                    if (line.startsWith("DEEPSEEK_API_KEY=")) {
                        String v = line.substring("DEEPSEEK_API_KEY=".length()).trim();
                        if (!v.isEmpty()) {
                            return v;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // 忽略读取异常，按未配置处理
        }
        return null;
    }

    // ============ 数据服务假数据 ============

    static Map<String, Object> buildMockDataServiceData() {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("province", "广东");
        ctx.put("batch", "本科批");
        ctx.put("subjectType", "物理类");
        ctx.put("level", 3);
        ctx.put("studentId", 10086L);
        ctx.put("userId", 1L);

        // 考生档案
        Map<String, Object> student = new LinkedHashMap<>();
        student.put("studentId", 10086L);
        student.put("name", "李华");
        student.put("province", "广东");
        student.put("totalScore", 600);
        student.put("rank", 25000);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "深圳实验学校");
        ctx.put("student", student);

        // 志愿列表
        List<Map<String, Object>> aspirations = new ArrayList<>();
        String[][] schools = {
            {"中山大学", "101", "冲", "计算机类,软件工程", "true"},
            {"华南理工大学", "102", "冲", "自动化,电子信息类", "true"},
            {"暨南大学", "103", "冲", "临床医学,口腔医学", "false"},
            {"深圳大学", "201", "稳", "计算机科学与技术,软件工程,人工智能", "true"},
            {"广东工业大学", "202", "稳", "自动化,电气工程及其自动化", "true"},
            {"华南师范大学", "203", "保", "数学与应用数学,物理学,统计学", "true"},
            {"广州大学", "301", "保", "计算机科学与技术,数据科学与大数据技术", "true"},
            {"南方医科大学", "302", "保", "临床医学,药学", "false"}
        };
        for (String[] s : schools) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("universityName", s[0]);
            a.put("universityCode", s[1]);
            a.put("cwbType", s[2]);
            a.put("majors", s[3]);
            a.put("isAdjust", s[4]);
            aspirations.add(a);
        }
        ctx.put("aspirations", aspirations);

        // 薪酬趋势 (数据服务提供)
        List<Map<String, Object>> salaryTrendList = new ArrayList<>();
        salaryTrendList.add(Map.of("majorName", "计算机类", "entryLevelSalary", "8000元/月", "salaryAfter2Year", "12000元/月", "salaryAfter5Years", "20000元/月", "dataSource", "2024年全国高校毕业生薪酬指数报告"));
        salaryTrendList.add(Map.of("majorName", "电子信息类", "entryLevelSalary", "7000元/月", "salaryAfter2Year", "10000元/月", "salaryAfter5Years", "15000元/月", "dataSource", "2024年全国高校毕业生薪酬指数报告"));
        salaryTrendList.add(Map.of("majorName", "临床医学", "entryLevelSalary", "10000元/月", "salaryAfter2Year", "18000元/月", "salaryAfter5Years", "25000元/月", "dataSource", "2024年全国高校毕业生薪酬指数报告"));
        ctx.put("salaryTrendList", salaryTrendList);

        // 就业指标 (数据服务提供)
        List<Map<String, Object>> employmentByMajor = new ArrayList<>();
        employmentByMajor.add(Map.of("majorName", "计算机类", "employmentRate", 95, "demandGrowth", 45));
        employmentByMajor.add(Map.of("majorName", "电子信息类", "employmentRate", 92, "demandGrowth", 30));
        employmentByMajor.add(Map.of("majorName", "临床医学", "employmentRate", 98, "demandGrowth", 15));
        ctx.put("employmentByMajor", employmentByMajor);

        // 院校录取趋势 (数据服务提供)
        List<Map<String, Object>> admissionTrendList = new ArrayList<>();
        admissionTrendList.add(Map.of("universityName", "中山大学", "rankTrends", List.of(
            Map.of("year", 2024, "rank", 18000), Map.of("year", 2023, "rank", 19000), Map.of("year", 2022, "rank", 20000))));
        admissionTrendList.add(Map.of("universityName", "华南理工大学", "rankTrends", List.of(
            Map.of("year", 2024, "rank", 21000), Map.of("year", 2023, "rank", 22000), Map.of("year", 2022, "rank", 23000))));
        admissionTrendList.add(Map.of("universityName", "深圳大学", "rankTrends", List.of(
            Map.of("year", 2024, "rank", 22000), Map.of("year", 2023, "rank", 23500), Map.of("year", 2022, "rank", 24000))));
        ctx.put("admissionTrendList", admissionTrendList);

        // 行业分布
        List<Map<String, Object>> industryDistributionList = new ArrayList<>();
        industryDistributionList.add(Map.of("industryName", "互联网/IT", "proportion", 35));
        industryDistributionList.add(Map.of("industryName", "金融科技", "proportion", 20));
        industryDistributionList.add(Map.of("industryName", "智能制造", "proportion", 15));
        industryDistributionList.add(Map.of("industryName", "教育科研", "proportion", 12));
        industryDistributionList.add(Map.of("industryName", "医疗健康", "proportion", 10));
        industryDistributionList.add(Map.of("industryName", "其他", "proportion", 8));
        ctx.put("industryDistributionList", industryDistributionList);

        // 适合职位
        List<Map<String, Object>> suitablePositions = new ArrayList<>();
        suitablePositions.add(Map.of("positionName", "软件工程师", "feature", "需求量大"));
        suitablePositions.add(Map.of("positionName", "AI算法工程师", "feature", "薪资领先"));
        suitablePositions.add(Map.of("positionName", "数据分析师", "feature", "跨行业适用"));
        suitablePositions.add(Map.of("positionName", "嵌入式工程师", "feature", "稳定性强"));
        suitablePositions.add(Map.of("positionName", "产品经理", "feature", "发展空间大"));
        suitablePositions.add(Map.of("positionName", "临床医生", "feature", "社会地位高"));
        ctx.put("suitablePositions", suitablePositions);

        // 全省考生总数
        ctx.put("totalCandidates", Map.of("province", "广东", "subjectType", "物理类", "totalCandidates", 350000, "year", 2024));

        // 批次投档规则
        ctx.put("batchRule", Map.of("province", "广东", "batch", "本科批",
            "admissionRule", "院校专业组平行志愿投档模式", "volunteerCount", 45, "adjustmentRule", "服从调剂"));

        // 专业选科要求
        List<Map<String, Object>> requiredSubjects = new ArrayList<>();
        requiredSubjects.add(Map.of("majorName", "计算机科学与技术", "requiredSubjects", "物理", "subjectType", "物理类"));
        requiredSubjects.add(Map.of("majorName", "临床医学", "requiredSubjects", "物理+化学", "subjectType", "物理类"));
        requiredSubjects.add(Map.of("majorName", "自动化", "requiredSubjects", "物理", "subjectType", "物理类"));
        ctx.put("requiredSubjects", requiredSubjects);

        // 去重专业列表 (引擎计算)
        List<String> majorList = Arrays.asList(
            "计算机科学与技术", "软件工程", "人工智能", "数据科学与大数据技术",
            "电子信息工程", "通信工程", "自动化", "电气工程及其自动化",
            "临床医学", "口腔医学", "药学", "数学与应用数学",
            "物理学", "统计学", "金融学", "会计学", "法学"
        );
        ctx.put("majorList", majorList);

        return ctx;
    }

    // ============ Agent 调用 ============

    static void callAgent1(OpenAIChatModel model, Map<String, Object> ctx,
                           Map<String, Object> ai, Map<String, String> meta, Map<String, String> fallback) {
        try {
            ReActAgent agent = ReActAgent.builder()
                .name("zy-rationality")
                .sysPrompt("""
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

                    ## 铁律
                    1. 数据上下文中的数值原样引用，禁止修改
                    2. 数据缺失标注"暂无数据"
                    3. 推断标注"基于通用常识，仅供参考"
                    4. 严禁在JSON外输出markdown标记或解释文字
                    """)
                .model(model)
                .maxIters(1)
                .maxRetries(1)
                .build();

            String prompt = buildRationalityPrompt(ctx);
            Msg result = agent.call(List.of(new UserMessage(prompt)),
                    io.agentscope.core.agent.RuntimeContext.builder().build())
                .timeout(Duration.ofSeconds(45))
                .onErrorResume(e -> null)
                .block();

            if (result == null || result.getTextContent() == null) {
                throw new RuntimeException("Agent① 返回空");
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> out = om.readValue(extractJson(result.getTextContent()), Map.class);
            Object rcObj = out.get("rationalityCheck");
            System.out.println("   rationalityCheck 类型: " + (rcObj != null ? rcObj.getClass().getSimpleName() : "null"));
            System.out.println("   rationalityCheck 内容: " + toJson(rcObj).substring(0, Math.min(300, toJson(rcObj).length())));
            if (rcObj instanceof List) {
                // AI 返回数组格式 [{"keyword":"subjectMatch","detail":"匹配，说明"}, ...]，转为 Map
                @SuppressWarnings("unchecked")
                List<Object> rcList = (List<Object>) rcObj;
                Map<String, Object> rcMap = new LinkedHashMap<>();
                String lastDetail = "";
                for (Object item : rcList) {
                    if (item instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> m = (Map<String, Object>) item;
                        String checkName = null;
                        String keyword = null;
                        String detail = null;
                        for (var entry : m.entrySet()) {
                            if ("detail".equals(entry.getKey())) {
                                detail = String.valueOf(entry.getValue());
                            } else {
                                checkName = entry.getKey();
                                keyword = String.valueOf(entry.getValue());
                            }
                        }
                        if (checkName != null && detail != null) {
                            String cleanDetail = detail.replaceAll("\\*\\*([^*]+)\\*\\*", "$1");
                            rcMap.put(checkName, keyword + "，" + cleanDetail);
                        }
                        if (detail != null) {
                            lastDetail = detail.replaceAll("\\*\\*([^*]+)\\*\\*", "$1");
                        }
                    } else if (item != null) {
                        lastDetail = String.valueOf(item).replaceAll("\\*\\*([^*]+)\\*\\*", "$1");
                    }
                }
                if (!rcMap.containsKey("detail")) {
                    rcMap.put("detail", lastDetail.isEmpty() ? "详细分析" : lastDetail);
                }
                rcObj = rcMap;
                System.out.println("   已从数组转为 Map, keys=" + rcMap.keySet());
                for (var e : rcMap.entrySet()) {
                    System.out.println("     " + e.getKey() + " = " + String.valueOf(e.getValue()).substring(0, Math.min(50, String.valueOf(e.getValue()).length())));
                }
            }
            ai.put("overallEvaluation", out.get("overallEvaluation"));
            ai.put("rationalityCheck", rcObj);
            ai.put("batchInfo", out.get("batchInfo"));
            ai.put("scoreRankAnalysis", out.get("scoreRankAnalysis"));
            meta.put("rationality", "OK");
            System.out.println("   Agent① 完成, overallEvaluation长度=" + String.valueOf(out.get("overallEvaluation")).length());
        } catch (Exception e) {
            System.err.println("   Agent① 降级: " + e.getMessage());
            meta.put("rationality", "FALLBACK");
            fallback.put("rationality", "志愿合理性分析暂不可用。");
        }
    }

    static void callAgent2(OpenAIChatModel model, Map<String, Object> ctx,
                           Map<String, Object> ai, Map<String, String> meta, Map<String, String> fallback) {
        try {
            ReActAgent agent = ReActAgent.builder()
                .name("zy-employment")
                .sysPrompt("""
                    你是一个高校专业就业分析助手。基于提供的专业列表和就业数据，撰写就业分析文本。

                    ## 你要生成的JSON字段
                    1. majorEmploymentAnalysis: 按专业方向分段分析（300字左右，分段）
                    2. employmentTrend.overallTrend: 整体就业趋势描述（100字以内）

                    ## 铁律
                    1. 数据上下文中的薪酬/就业率/需求增长数据原样引用，禁止修改
                    2. 数据不足时该字段输出"暂无可用数据"
                    3. 严禁在JSON外输出markdown标记或解释文字
                    """)
                .model(model)
                .maxIters(1)
                .maxRetries(1)
                .build();

            String prompt = "## 专业列表\n```json\n" + toJson(ctx.get("majorList")) + "\n```\n"
                + "## 薪酬趋势数据(引用)\n```json\n" + toJson(ctx.get("salaryTrendList")) + "\n```\n"
                + "## 就业指标数据(引用)\n```json\n" + toJson(ctx.get("employmentByMajor")) + "\n```\n"
                + "请生成就业市场分析JSON。";

            Msg result = agent.call(List.of(new UserMessage(prompt)),
                    io.agentscope.core.agent.RuntimeContext.builder().build())
                .timeout(Duration.ofSeconds(45))
                .onErrorResume(e -> null)
                .block();

            if (result == null || result.getTextContent() == null) {
                throw new RuntimeException("Agent② 返回空");
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> out = om.readValue(extractJson(result.getTextContent()), Map.class);
            ai.put("majorEmploymentAnalysis", out.get("majorEmploymentAnalysis"));
            ai.put("employmentTrend", out.get("employmentTrend"));
            meta.put("employment", "OK");
            System.out.println("   Agent② 完成, majorEmploymentAnalysis长度=" + String.valueOf(out.get("majorEmploymentAnalysis")).length());
        } catch (Exception e) {
            System.err.println("   Agent② 降级: " + e.getMessage());
            meta.put("employment", "FALLBACK");
            fallback.put("employment", "就业市场分析暂不可用。");
        }
    }

    static void callAgent3(OpenAIChatModel model, Map<String, Object> ctx,
                           Map<String, Object> ai, Map<String, String> meta, Map<String, String> fallback) {
        try {
            Toolkit toolkit = new Toolkit();
            ReActAgent agent = ReActAgent.builder()
                .name("zy-recommend")
                .sysPrompt("""
                    你是一个高考志愿推荐与总结助手。基于考生成绩位次、志愿表、录取趋势数据和合理性分析摘要，给出录取趋势分析、最有机会投档的志愿推荐和整体总结。近三年录取位次数据已由数据服务提供（见数据上下文admissionTrendList），直接引用即可。

                    ## 你要生成的JSON字段
                    1. admissionTrendList: 3 所学校，每校 {universityName, rankTrends(引用数据上下文), analysis}
                    2. recommendedVolunteer: 推荐志愿 {volunteerCode, universityName, majorName, admissionRate, comment}
                    3. conclusionAdvice: 总结建议 {overallSummary, suggestions}

                    ## 铁律
                    1. recommendedVolunteer.universityName只能从志愿表选取
                    2. rankTrends 必须引用数据上下文 admissionTrendList 中对应院校的数据，禁止编造
                    3. admissionRate 为 0-1 小数
                    4. 合理性结论缺失时禁止断言填报合理性
                    5. 严禁在JSON外输出markdown标记
                    """)
                .model(model)
                .toolkit(toolkit)
                .maxIters(4)
                .maxRetries(1)
                .build();

            String prompt = buildRecommendPrompt(ctx, ai, meta);
            Msg result = agent.call(List.of(new UserMessage(prompt)),
                    io.agentscope.core.agent.RuntimeContext.builder().build())
                .timeout(Duration.ofSeconds(45))
                .onErrorResume(e -> null)
                .block();

            if (result == null || result.getTextContent() == null) {
                throw new RuntimeException("Agent③ 返回空");
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> out = om.readValue(extractJson(result.getTextContent()), Map.class);

            // 事实校验: recommendedVolunteer.universityName 必须在志愿表中
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> aspList = (List<Map<String, Object>>) ctx.get("aspirations");
            @SuppressWarnings("unchecked")
            Map<String, Object> rec = (Map<String, Object>) out.get("recommendedVolunteer");
            if (rec != null && rec.get("universityName") != null) {
                boolean found = aspList.stream()
                    .anyMatch(a -> rec.get("universityName").equals(a.get("universityName")));
                if (!found) {
                    throw new RuntimeException("推荐院校不在志愿表中: " + rec.get("universityName"));
                }
            }

            ai.put("admissionTrendList", out.get("admissionTrendList"));
            ai.put("recommendedVolunteer", out.get("recommendedVolunteer"));
            ai.put("conclusionAdvice", out.get("conclusionAdvice"));
            meta.put("recommend", "OK");
            System.out.println("   Agent③ 完成, recommendedVolunteer=" + (rec != null ? rec.get("universityName") : "null"));
        } catch (Exception e) {
            System.err.println("   Agent③ 降级: " + e.getMessage());
            meta.put("recommend", "FALLBACK");
            fallback.put("recommend", "录取趋势与总结暂不可用。");
            ai.remove("admissionTrendList");
            ai.remove("recommendedVolunteer");
            ai.remove("conclusionAdvice");
        }
    }

    // ============ Prompt 构建 ============

    static String buildRationalityPrompt(Map<String, Object> ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n").append(serializeAspirations(ctx));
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

    static String buildRecommendPrompt(Map<String, Object> ctx, Map<String, Object> ai, Map<String, String> meta) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n").append(serializeAspirations(ctx));
        Object admissionData = ctx.get("admissionTrendList");
        if (admissionData != null) {
            sb.append("\n## 院校录取趋势数据(引用)\n```json\n").append(toJson(admissionData)).append("\n```\n");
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

    static String serializeAspirations(Map<String, Object> ctx) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list = (List<Map<String, Object>>) ctx.get("aspirations");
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

    // ============ 模板渲染 ============

    static String loadTemplate() throws IOException {
        String sqlContent = Files.readString(Path.of(
            "report-engine/src/main/resources/db/migration/common/V13__zhiyuan_e1_old_style.sql"));
        int start = sqlContent.indexOf("html_content = '") + 17;
        int end = sqlContent.indexOf("',\n  data_source_config", start);
        if (start > 16 && end > start) {
            return sqlContent.substring(start, end).replace("''", "'");
        }
        throw new RuntimeException("无法从 V13 提取模板");
    }

    static String renderTemplate(String templateSource, Map<String, Object> data) throws Exception {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setNumberFormat("computer");
        cfg.setAPIBuiltinEnabled(false);
        StringTemplateLoader loader = new StringTemplateLoader();
        loader.putTemplate("e2e", templateSource);
        cfg.setTemplateLoader(loader);
        Template t = cfg.getTemplate("e2e");
        StringWriter sw = new StringWriter();
        t.process(data, sw);
        return sw.toString();
    }

    // ============ 辅助 ============

    static String extractJson(String content) {
        int start = content.indexOf("{");
        int end = content.lastIndexOf("}") + 1;
        if (start >= 0 && end > start) return content.substring(start, end);
        return content;
    }

    static String toJson(Object obj) {
        try { return om.writeValueAsString(obj); } catch (Exception e) { return String.valueOf(obj); }
    }
}
