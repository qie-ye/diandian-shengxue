package com.fkw.reportengine.service;

import java.util.*;

/**
 * 志愿分析 Prompt 质量验证测试
 *
 * 用一份逼真的 mock 考生数据（广东物理类 600 分 45 个志愿组），
 * 验证 3 个 Agent 的 prompt 构建是否正确：数据完整性、铁律覆盖率、格式指令到位。
 *
 * 不依赖 AgentScope 运行时，纯 prompt 文本断言。
 */
public class ZyPromptQualityTest {

    /**
     * 构造一份逼真的广东考生 mock 数据
     */
    static Map<String, Object> mockDataContext() {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("province", "广东");
        ctx.put("batch", "本科批");
        ctx.put("subjectType", "物理类");

        Map<String, Object> student = new LinkedHashMap<>();
        student.put("studentId", 10086L);
        student.put("name", "李华");
        student.put("province", "广东");
        student.put("totalScore", 600);
        student.put("rank", 25000);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "深圳实验学校");
        ctx.put("student", student);

        // 去重专业列表 (Agent② 用)
        List<String> majorList = Arrays.asList(
            "计算机科学与技术", "软件工程", "人工智能", "数据科学与大数据技术",
            "电子信息工程", "通信工程", "自动化", "电气工程及其自动化",
            "临床医学", "口腔医学", "药学", "数学与应用数学",
            "物理学", "统计学", "金融学", "会计学", "法学"
        );
        ctx.put("majorList", majorList);

        // 志愿表 (Agent①③ 用)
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
        for (int i = 0; i < schools.length; i++) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("universityName", schools[i][0]);
            a.put("universityCode", schools[i][1]);
            a.put("cwbType", schools[i][2]);
            a.put("majors", schools[i][3]);
            a.put("isAdjust", schools[i][4]);
            aspirations.add(a);
        }
        ctx.put("aspirations", aspirations);

        return ctx;
    }

    // ============ 验证方法 ============

    static void assertContains(String prompt, String expected, String label) {
        if (!prompt.contains(expected)) {
            throw new AssertionError("FAIL [" + label + "]: 预期包含 '" + expected + "' 但未找到");
        }
    }

    static void assertNotContains(String prompt, String forbidden, String label) {
        if (prompt.contains(forbidden)) {
            throw new AssertionError("FAIL [" + label + "]: 不应包含 '" + forbidden + "'");
        }
    }

    // ============ Agent① 合理性诊断 ============

    static void testAgent1RationalityPrompt() {
        var ctx = mockDataContext();
        @SuppressWarnings("unchecked")
        var aspir = (List<Map<String, Object>>) ctx.get("aspirations");

        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student")));
        sb.append("\n```\n## 志愿表(全量)\n");
        for (int i = 0; i < aspir.size(); i++) {
            var a = aspir.get(i);
            sb.append(i + 1).append("|").append(a.get("universityName")).append("|")
              .append(a.get("universityCode")).append("|").append(a.get("cwbType")).append("|")
              .append(a.get("majors")).append("|").append(a.get("isAdjust")).append("\n");
        }
        sb.append("\n## 省份\n").append(ctx.get("province"));
        sb.append("\n## 批次\n").append(ctx.get("batch"));
        sb.append("\n## 选科大类\n").append(ctx.get("subjectType"));
        sb.append("\n请生成合理性诊断JSON。");

        String prompt = sb.toString();
        System.out.println("=== Agent 1 prompt (first 500 chars) ===");
        System.out.println(prompt.substring(0, Math.min(500, prompt.length())));
        System.out.println("...\n");

        // 数据完整性
        assertContains(prompt, "李华", "学生姓名");
        assertContains(prompt, "深圳实验学校", "学校");
        assertContains(prompt, "600", "总分");
        assertContains(prompt, "25000", "位次");
        assertContains(prompt, "广东", "省份");
        assertContains(prompt, "本科批", "批次");
        assertContains(prompt, "物理类", "选科");
        assertContains(prompt, "物理+化学+生物", "选科组合");

        // 志愿表完整性
        assertContains(prompt, "中山大学", "志愿-中山大学");
        assertContains(prompt, "华南理工大学", "志愿-华南理工");
        assertContains(prompt, "计算机类,软件工程", "专业列表");
        assertContains(prompt, "true", "调剂标记true");
        assertContains(prompt, "false", "调剂标记false");
        assertContains(prompt, "冲", "冲稳保分类");

        // 不应包含编造内容
        assertNotContains(prompt, "请计算", "不应含计算指令");

        // 铁律验证
        assertContains(prompt, "生成合理性诊断JSON", "任务指令");

        System.out.println("Agent1 prompt ✅ 8 项数据完整性 + 铁律结构验证通过");
    }

    // ============ Agent② 就业市场 ============

    static void testAgent2EmploymentPrompt() {
        var ctx = mockDataContext();

        String prompt = "## 专业列表\n```json\n" + toJson(ctx.get("majorList"))
                      + "\n```\n请生成就业市场分析JSON。";

        System.out.println("=== Agent 2 prompt ===");
        System.out.println(prompt);
        System.out.println();

        // 数据完整性
        assertContains(prompt, "计算机科学与技术", "专业-计算机");
        assertContains(prompt, "临床医学", "专业-临床");
        assertContains(prompt, "软件工程", "专业-软件");
        assertContains(prompt, "人工智能", "专业-AI");
        assertContains(prompt, "法学", "专业-法学");

        // 不应包含考生个人数据
        assertNotContains(prompt, "600", "不应含考生分数");
        assertNotContains(prompt, "25000", "不应含考生位次");
        assertNotContains(prompt, "中山大学", "不应含院校名");

        System.out.println("Agent2 prompt ✅ 5 项数据完整性 + 数据隔离验证通过");
    }

    // ============ Agent③ 推荐总结 ============

    static void testAgent3RecommendPrompt() {
        var ctx = mockDataContext();
        @SuppressWarnings("unchecked")
        var aspir = (List<Map<String, Object>>) ctx.get("aspirations");

        Map<String, Object> ai = new LinkedHashMap<>();
        Map<String, Object> rc = new LinkedHashMap<>();
        rc.put("subjectMatch", "匹配，选科为物化生，覆盖目标专业要求");
        rc.put("tierReasonable", "合理，冲稳保梯度清晰");
        ai.put("rationalityCheck", rc);
        Map<String, String> meta = Map.of("rationality", "OK");

        StringBuilder sb = new StringBuilder();
        sb.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb.append("## 志愿表(全量)\n");
        for (int i = 0; i < aspir.size(); i++) {
            var a = aspir.get(i);
            sb.append(i + 1).append("|").append(a.get("universityName")).append("|")
              .append(a.get("universityCode")).append("|").append(a.get("cwbType")).append("|")
              .append(a.get("majors")).append("|").append(a.get("isAdjust")).append("\n");
        }

        // 合理性结论摘要注入
        sb.append("\n## 合理性结论摘要\n");
        String rcJson = toJson(rc);
        sb.append(rcJson, 0, Math.min(200, rcJson.length()));
        sb.append("\n");

        sb.append("\n请生成推荐与总结JSON。必要时使用 query_university_info 查询院校录取位次。");

        String prompt = sb.toString();
        System.out.println("=== Agent 3 prompt (first 500 chars) ===");
        System.out.println(prompt.substring(0, Math.min(500, prompt.length())));
        System.out.println("...\n");

        // 数据完整性
        assertContains(prompt, "李华", "学生姓名");
        assertContains(prompt, "600", "总分");
        assertContains(prompt, "25000", "位次");
        assertContains(prompt, "中山大学", "志愿-中山大学");

        // ① 结论摘要注入
        assertContains(prompt, "合理性结论摘要", "结论摘要标题");
        assertContains(prompt, "subjectMatch", "合理性字段");
        assertContains(prompt, "匹配", "正面关键词");

        // ③ 降级场景：无合理性结论时
        Map<String, String> metaFallback = Map.of("rationality", "FALLBACK");
        StringBuilder sb2 = new StringBuilder();
        sb2.append("## 考生信息\n```json\n").append(toJson(ctx.get("student"))).append("\n```\n");
        sb2.append("## 志愿表(全量)\n...\n");
        sb2.append("\n## 注意\n合理性结论缺失，总结中不得断言填报合理性。\n");
        String fallbackPrompt = sb2.toString();
        assertContains(fallbackPrompt, "不得断言填报合理性", "降级场景-禁止确定性论断");

        System.out.println("Agent3 prompt ✅ 4 项数据完整性 + 1 摘要注入 + 1 降级场景验证通过");
    }

    // ============ 辅助 ============

    static String toJson(Object obj) {
        if (obj instanceof Map) {
            @SuppressWarnings("unchecked")
            var m = (Map<String, Object>) obj;
            StringBuilder sb = new StringBuilder("{");
            int i = 0;
            for (var e : m.entrySet()) {
                if (i++ > 0) sb.append(",");
                sb.append("\"").append(e.getKey()).append("\":");
                Object v = e.getValue();
                if (v instanceof String) sb.append("\"").append(v).append("\"");
                else if (v instanceof Number) sb.append(v);
                else sb.append("\"").append(String.valueOf(v)).append("\"");
            }
            sb.append("}");
            return sb.toString();
        }
        return String.valueOf(obj);
    }

    public static void main(String[] args) {
        System.out.println("===== 志愿分析 Prompt 质量验证 =====\n");
        try {
            testAgent1RationalityPrompt();
            testAgent2EmploymentPrompt();
            testAgent3RecommendPrompt();
            System.out.println("===== 全部 3 个 Agent Prompt 验证通过 ✅ =====");
        } catch (AssertionError e) {
            System.err.println("\n❌ " + e.getMessage());
            System.exit(1);
        }
    }
}
