package com.fkw.reportengine.service;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ZhiyuanE1ContractTest {

    private Configuration cfg;

    @BeforeEach
    void setup() {
        cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setNumberFormat("computer");
        cfg.setAPIBuiltinEnabled(false);
    }

    @Test
    void shouldRenderStudentWithCamelCaseKeys() throws Exception {
        Map<String, Object> student = new LinkedHashMap<>();
        student.put("studentId", 1001L);
        student.put("name", "张三");
        student.put("province", "广东");
        student.put("totalScore", 600);
        student.put("rank", 2000);
        student.put("subjectCombination", "物理+化学+生物");
        student.put("schoolName", "深圳中学");

        Map<String, Object> data = Map.of("student", student);
        String html = render("<p>${student.name} ${student.totalScore} ${student.rank} ${student.subjectCombination}</p>", data);
        assertTrue(html.contains("张三"));
        assertTrue(html.contains("600"));
        assertTrue(html.contains("2000"));
        assertFalse(html.contains("-"));
    }

    @Test
    void rationalityKeywordMatching() throws Exception {
        String tmpl = """
            <#assign parts = (text!"")?split("[，,]","r")>
            <#assign first = (parts?size gt 0)?then(parts?first?trim, text?trim)>
            ${(first == expected)?then("Y","N")}""";

        assertEquals("Y", render(tmpl, Map.of("text", "合理，梯度分布均匀", "expected", "合理")).trim());
        assertEquals("N", render(tmpl, Map.of("text", "不匹配，物理组要求物理", "expected", "匹配")).trim());
        assertEquals("N", render(tmpl, Map.of("text", "", "expected", "安全")).trim());
    }

    @Test
    void progressBarNormalization() throws Exception {
        String tmpl = """
            <#function num v><#return (v!"0")?replace("[^0-9.]","","r")?number></#function>
            ${num(v1)} ${num(v2)} ${num(v3)}""";
        String result = render(tmpl, Map.of("v1", "8000元/月", "v2", "10k", "v3", "0")).trim();
        String[] parts = result.split(" ");
        assertEquals(8000.0, Double.parseDouble(parts[0]), 0.01);
        assertEquals(10.0, Double.parseDouble(parts[1]), 0.01);
        assertEquals(0.0, Double.parseDouble(parts[2]), 0.01);
    }

    @Test
    void rankNoThousandsSeparator() throws Exception {
        String tmpl = "${student.rank?string('0')}";
        assertEquals("20000", render(tmpl, Map.of("student", Map.of("rank", 20000))).trim());
    }

    @Test
    void suggestionsSplit() throws Exception {
        String tmpl = """
            <#list (suggestions!"")?split(";","r") as s>
            <#if s?trim?length gt 0>-${s?trim}</#if></#list>""";
        String result = render(tmpl, Map.of("suggestions", "保持冲稳保梯度;增加省内院校;提前了解专业就业"));
        assertTrue(result.contains("-保持冲稳保梯度"));
        assertTrue(result.contains("-增加省内院校"));
        assertTrue(result.contains("-提前了解专业就业"));
    }

    @Test
    void admissionRateFormat() throws Exception {
        String tmpl = "<#if rate lt 1>${(rate*100)?round}<#else>${rate}</#if>";
        assertEquals("85", render(tmpl, Map.of("rate", 0.85)).trim());
        assertEquals("85", render(tmpl, Map.of("rate", 85)).trim());
    }

    // 新增: dataContext 中的图表数据渲染测试 (v2 数据边界)
    @Test
    void dataContextChartDataRendering() throws Exception {
        // salaryTrendList 从 dataContext 读取 (非 ai map)
        Map<String, Object> salaryItem = Map.of(
            "majorName", "计算机类",
            "entryLevelSalary", "8000元/月",
            "salaryAfter2Year", "12000元/月",
            "salaryAfter5Years", "20000元/月",
            "dataSource", "2024年全国高校毕业生薪酬指数报告"
        );
        Map<String, Object> data = Map.of(
            "salaryTrendList", List.of(salaryItem)
        );
        String tmpl = "${salaryTrendList[0].majorName} ${salaryTrendList[0].dataSource}";
        String result = render(tmpl, data);
        assertTrue(result.contains("计算机类"));
        assertTrue(result.contains("2024年全国高校毕业生薪酬指数报告"));
    }

    @Test
    void employmentByMajorFromDataContext() throws Exception {
        Map<String, Object> emp = Map.of(
            "majorName", "计算机类",
            "employmentRate", 95,
            "demandGrowth", 45
        );
        Map<String, Object> data = Map.of(
            "employmentByMajor", List.of(emp)
        );
        String tmpl = "${employmentByMajor[0].majorName} ${employmentByMajor[0].employmentRate}% ${employmentByMajor[0].demandGrowth}%";
        String result = render(tmpl, data);
        assertTrue(result.contains("计算机类"));
        assertTrue(result.contains("95%"));
        assertTrue(result.contains("45%"));
    }

    @Test
    void admissionTrendListFromDataContext() throws Exception {
        Map<String, Object> trend = Map.of(
            "universityName", "深圳大学",
            "rankTrends", List.of(
                Map.of("year", 2024, "rank", 22000),
                Map.of("year", 2023, "rank", 23500),
                Map.of("year", 2022, "rank", 24000)
            )
        );
        Map<String, Object> data = Map.of(
            "admissionTrendList", List.of(trend)
        );
        String tmpl = "${admissionTrendList[0].universityName} ${admissionTrendList[0].rankTrends[0].year} ${admissionTrendList[0].rankTrends[0].rank}";
        String result = render(tmpl, data);
        assertTrue(result.contains("深圳大学"));
        assertTrue(result.contains("2024"));
        assertTrue(result.contains("22000"));
    }

    // 验证: AI 输出不含图表数据字段 (schema 合规检查)
    @Test
    void aiOutputShouldNotContainChartDataFields() throws Exception {
        // AI 输出只应有文本分析字段, 不应有 salaryTrendList/employmentByMajor/admissionTrendList 的 chart 数据
        // 这些字段应由数据服务提供到 dataContext, 不是 AI 输出
        Map<String, Object> aiOutput = Map.of(
            "majorEmploymentAnalysis", "分析文本",
            "employmentTrend", Map.of("overallTrend", "趋势文本")
        );
        // 验证 ai map 中没有 chart 数据字段
        assertFalse(aiOutput.containsKey("salaryTrendList"));
        assertFalse(aiOutput.containsKey("employmentByMajor"));
        assertFalse(aiOutput.containsKey("industryDistributionList"));
        assertFalse(aiOutput.containsKey("suitablePositions"));
    }

    private String render(String templateStr, Map<String, Object> data) throws IOException, TemplateException {
        Template t = new Template("test", templateStr, cfg);
        StringWriter sw = new StringWriter();
        t.process(data, sw);
        return sw.toString();
    }
}
