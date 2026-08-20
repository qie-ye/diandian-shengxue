package com.fkw.reportengine;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;

import java.time.Duration;
import java.util.*;

/**
 * Prompt 调优验证 — 用真实 DeepSeek API 调 3 个 Agent
 *
 * 运行前: 确保代理已开（能访问 api.deepseek.com）
 * API Key: 从环境变量或项目根 .env 读取（DEEPSEEK_API_KEY，不硬编码密钥）
 */
public class PromptTuningRunner {

    private static final ObjectMapper om = new ObjectMapper();

    public static void main(String[] args) {
        String apiKey = loadApiKey();
        if (apiKey == null) {
            System.out.println("未配置 DEEPSEEK_API_KEY（环境变量或项目根 .env），请先配置后重试");
            return;
        }
        System.out.println("===== Prompt 调优验证 (真实 DeepSeek API) =====\n");

        OpenAIChatModel model = OpenAIChatModel.builder()
            .apiKey(apiKey)
            .baseUrl("https://api.deepseek.com/v1")
            .modelName("deepseek-chat")
            .stream(false)
            .formatter(new DeepSeekFormatter())
            .build();

        // Agent①: 合理性诊断
        System.out.println("--- Agent① 合理性诊断 ---");
        testAgent1(model);

        // Agent②: 就业市场
        System.out.println("\n--- Agent② 就业市场 ---");
        testAgent2(model);

        // Agent③: 推荐总结
        System.out.println("\n--- Agent③ 推荐总结 ---");
        testAgent3(model);

        System.out.println("\n===== 调优验证完成 =====");
    }

    // API Key 从环境变量或项目根 .env 读取；未配置返回 null（调用方决定退出）
    static String loadApiKey() {
        String env = System.getenv("DEEPSEEK_API_KEY");
        if (env != null && !env.isBlank() && !env.startsWith("your-")) {
            return env.trim();
        }
        try {
            java.nio.file.Path p = java.nio.file.Path.of(".env");
            if (java.nio.file.Files.exists(p)) {
                for (String line : java.nio.file.Files.readAllLines(p)) {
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

    static void testAgent1(OpenAIChatModel model) {
        String prompt = buildAgent1Prompt();
        ReActAgent agent = ReActAgent.builder()
            .name("zy-rationality-test")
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

        callAndVerify(agent, prompt, "Agent①", new String[]{
            "overallEvaluation", "rationalityCheck", "batchInfo", "scoreRankAnalysis",
            "subjectMatch", "tierReasonable", "levelEvaluation"
        });
    }

    static void testAgent2(OpenAIChatModel model) {
        String prompt = buildAgent2Prompt();
        ReActAgent agent = ReActAgent.builder()
            .name("zy-employment-test")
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

        callAndVerify(agent, prompt, "Agent②", new String[]{
            "majorEmploymentAnalysis", "employmentTrend", "overallTrend"
        });
    }

    static void testAgent3(OpenAIChatModel model) {
        String prompt = buildAgent3Prompt();
        Toolkit toolkit = new Toolkit();
        ReActAgent agent = ReActAgent.builder()
            .name("zy-recommend-test")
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

        callAndVerify(agent, prompt, "Agent③", new String[]{
            "admissionTrendList", "recommendedVolunteer", "conclusionAdvice",
            "universityName", "analysis", "admissionRate", "overallSummary"
        });
    }

    static void callAndVerify(ReActAgent agent, String prompt, String label, String[] expectedKeys) {
        try {
            System.out.println("调用中... prompt长度=" + prompt.length());
            Msg result = agent.call(List.of(new UserMessage(prompt)),
                    io.agentscope.core.agent.RuntimeContext.builder().build())
                .timeout(Duration.ofSeconds(45))
                .onErrorResume(e -> {
                    System.err.println("调用失败: " + e.getMessage());
                    return null;
                })
                .block();

            if (result == null || result.getTextContent() == null) {
                System.err.println("❌ " + label + " 返回空");
                return;
            }

            String content = result.getTextContent().trim();
            System.out.println("返回长度: " + content.length());
            System.out.println("返回前200字: " + content.substring(0, Math.min(200, content.length())) + "...");

            // 提取 JSON
            int start = content.indexOf("{");
            int end = content.lastIndexOf("}") + 1;
            if (start < 0 || end <= start) {
                System.err.println("❌ " + label + " 返回不含 JSON");
                return;
            }

            String jsonStr = content.substring(start, end);
            Map<String, Object> json = om.readValue(jsonStr, Map.class);

            // 验证关键字段
            int found = 0;
            for (String key : expectedKeys) {
                if (jsonStr.contains(key)) {
                    System.out.println("  ✅ " + key);
                    found++;
                } else {
                    System.out.println("  ⚠️ 缺少 " + key);
                }
            }

            // 验证无 markdown 标记
            if (content.contains("```json") || content.contains("```")) {
                System.out.println("  ⚠️ 包含 markdown 标记（需 parseOutput 提取）");
            } else {
                System.out.println("  ✅ 无 markdown 标记");
            }

            System.out.println(label + " 验证: " + found + "/" + expectedKeys.length + " 关键字段命中");

        } catch (Exception e) {
            System.err.println("❌ " + label + " 异常: " + e.getMessage());
        }
    }

    static String buildAgent1Prompt() {
        Map<String, Object> student = new LinkedHashMap<>();
        student.put("name", "李华");
        student.put("province", "广东");
        student.put("totalScore", 600);
        student.put("rank", 25000);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "深圳实验学校");

        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(student)).append("\n```\n");
        sb.append("## 志愿表(全量)\n");
        sb.append("1|中山大学|101|冲|计算机类,软件工程|true\n");
        sb.append("2|华南理工大学|102|冲|自动化,电子信息类|true\n");
        sb.append("3|暨南大学|103|冲|临床医学,口腔医学|false\n");
        sb.append("4|深圳大学|201|稳|计算机科学与技术,软件工程,人工智能|true\n");
        sb.append("5|广东工业大学|202|稳|自动化,电气工程及其自动化|true\n");
        sb.append("6|华南师范大学|203|保|数学与应用数学,物理学,统计学|true\n");
        sb.append("## 专业选科要求\n```json\n");
        sb.append("[{\"majorName\":\"计算机科学与技术\",\"requiredSubjects\":\"物理\",\"subjectType\":\"物理类\"}]\n");
        sb.append("```\n");
        sb.append("## 省份\n广东\n");
        sb.append("## 批次\n本科批\n");
        sb.append("## 选科大类\n物理类\n");
        sb.append("请生成合理性诊断JSON。");
        return sb.toString();
    }

    static String buildAgent2Prompt() {
        List<String> majorList = List.of(
            "计算机科学与技术", "软件工程", "人工智能", "数据科学与大数据技术",
            "电子信息工程", "通信工程", "自动化", "电气工程及其自动化",
            "临床医学", "口腔医学", "药学"
        );
        return "## 专业列表\n```json\n" + toJson(majorList) + "\n```\n请生成就业市场分析JSON。";
    }

    static String buildAgent3Prompt() {
        Map<String, Object> student = new LinkedHashMap<>();
        student.put("name", "李华");
        student.put("totalScore", 600);
        student.put("rank", 25000);

        List<Map<String, Object>> admissionTrends = new ArrayList<>();
        admissionTrends.add(Map.of("universityName", "中山大学", "rankTrends",
            List.of(Map.of("year", 2024, "rank", 18000), Map.of("year", 2023, "rank", 19000), Map.of("year", 2022, "rank", 20000))));
        admissionTrends.add(Map.of("universityName", "华南理工大学", "rankTrends",
            List.of(Map.of("year", 2024, "rank", 21000), Map.of("year", 2023, "rank", 22000), Map.of("year", 2022, "rank", 23000))));
        admissionTrends.add(Map.of("universityName", "深圳大学", "rankTrends",
            List.of(Map.of("year", 2024, "rank", 22000), Map.of("year", 2023, "rank", 23500), Map.of("year", 2022, "rank", 24000))));

        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(student)).append("\n```\n");
        sb.append("## 志愿表(全量)\n");
        sb.append("1|中山大学|101|冲|计算机类,软件工程|true\n");
        sb.append("2|华南理工大学|102|冲|自动化,电子信息类|true\n");
        sb.append("3|深圳大学|201|稳|计算机科学与技术,软件工程|true\n");
        sb.append("## 院校录取趋势数据(引用)\n```json\n").append(toJson(admissionTrends)).append("\n```\n");
        sb.append("## 合理性结论摘要\n");
        sb.append("{\"subjectMatch\":\"匹配，选科为物化生，覆盖目标专业要求\",\"tierReasonable\":\"合理，冲稳保梯度清晰\"}\n");
        sb.append("\n请生成推荐与总结JSON。");
        return sb.toString();
    }

    static String toJson(Object obj) {
        try { return om.writeValueAsString(obj); } catch (Exception e) { return String.valueOf(obj); }
    }
}
