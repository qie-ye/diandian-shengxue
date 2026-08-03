package com.fkw.reportengine;

import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.cache.StringTemplateLoader;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 端到端报告生成演示 — 用 mock 数据走完 FreeMarker 渲染 + OpenHTMLToPDF 生成
 *
 * 运行: mvn test-compile && java -cp "report-engine/target/test-classes;report-engine/target/classes" com.fkw.reportengine.ReportDemoRunner
 *
 * 输出: demo-report.html + demo-report.pdf (生成到当前目录)
 */
public class ReportDemoRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("===== 志愿分析报告端到端演示 =====");

        // 1. 构造 mock 数据
        Map<String, Object> dataContext = buildMockData();
        Map<String, Object> aiData = buildMockAiOutput();
        dataContext.put("ai", aiData);

        // 2. 加载模板
        String template = loadTemplate();
        System.out.println("模板加载: " + template.length() + " chars");

        // 3. FreeMarker 渲染 (standalone)
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setNumberFormat("computer");
        cfg.setAPIBuiltinEnabled(false);
        dataContext.put("reportTitle", "志愿诊断报告");

        String html;
        try {
            html = render(cfg, "demo", template, dataContext);
        } catch (Exception e) {
            System.err.println("模板渲染失败: " + e.getMessage());
            System.err.println("降级: 输出纯数据 HTML");
            html = buildFallbackHtml(dataContext);
        }

        // 4. 输出 HTML
        Files.writeString(java.nio.file.Path.of("demo-report.html"), html);
        System.out.println("HTML 已保存: demo-report.html (" + html.length() + " chars)");

        // 5. 生成 PDF
        try {
            // 使用 standalone FreeMarker 渲染后直接生成 PDF
            com.fkw.reportengine.render.PdfGenerator pdfGen = new com.fkw.reportengine.render.PdfGenerator(null);
            pdfGen.init();
            byte[] pdf = pdfGen.generate(html);
            Files.write(Path.of("demo-report.pdf"), pdf);
            System.out.println("PDF 已保存: demo-report.pdf (" + pdf.length / 1024 + " KB)");
        } catch (Exception e) {
            System.err.println("PDF 生成失败 (可能缺字体): " + e.getMessage());
            System.out.println("HTML 已生成，可手动在浏览器中打开查看");
        }

        System.out.println("===== 演示完成 =====");
        System.out.println("请在浏览器打开 demo-report.html 查看报告效果");
    }

    static Map<String, Object> buildMockData() {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("province", "广东");
        ctx.put("batch", "本科批");
        ctx.put("subjectType", "物理类");
        ctx.put("subjectCombination", "物理+化学+生物");
        ctx.put("schoolName", "深圳实验学校");

        Map<String, Object> student = new LinkedHashMap<>();
        student.put("score", 600);
        student.put("rank", 25000);
        ctx.put("student", student);

        // major_admission_history (data-asset 格式)
        List<Map<String, Object>> majors = new ArrayList<>();
        String[][] schools = {
            {"中山大学", "计算机科学与技术", "080901", "CHONG"},
            {"华南理工大学", "软件工程", "080902", "WEN"},
            {"暨南大学", "临床医学", "100201", "CHONG"},
            {"深圳大学", "计算机科学与技术", "080901", "WEN"},
            {"广东工业大学", "自动化", "080801", "WEN"},
            {"华南师范大学", "数学与应用数学", "070101", "BAO"},
            {"广州大学", "数据科学与大数据技术", "080910", "BAO"},
            {"南方医科大学", "药学", "100701", "BAO"}
        };
        int[][] rankHistory = {{18000,19000,20000},{21000,22000,23000},{15000,16000,17000},{22000,23000,23500},{24000,25000,25500},{28000,29000,30000},{32000,33000,34000},{35000,36000,37000}};
        int[][] scoreHistory = {{645,640,635},{625,620,615},{660,655,650},{620,615,610},{610,605,600},{590,585,580},{570,565,560},{560,555,550}};
        for (int i = 0; i < schools.length; i++) {
            Map<String, Object> maj = new LinkedHashMap<>();
            maj.put("collegeName", schools[i][0]);
            maj.put("majorName", schools[i][1]);
            maj.put("majorCode", schools[i][2]);
            maj.put("cwbType", schools[i][3]);
            List<Map<String, Object>> history = new ArrayList<>();
            for (int y = 0; y < 3; y++) {
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("year", 2025 - y);
                h.put("planNum", 15 + y);
                h.put("minRank", rankHistory[i][y]);
                h.put("minScore", scoreHistory[i][y]);
                history.add(h);
            }
            maj.put("history", history);
            majors.add(maj);
        }
        ctx.put("majorHistory", Map.of("majors", majors));

        // recommend_majors (Card 8)
        ctx.put("recommendMajors", Map.of("majors", List.of(
            Map.of("majorName", "计算机类", "majorCode", "A6",
                "matchReason", "与感兴趣学科方向相关；契合职业理想",
                "careers", List.of("软件工程师", "WEB前端开发", "软件测试", "IT技术支持"),
                "employmentRate", "88%-94%",
                "avgSalary", 96000.0, "avgThreeSalary", 144000.0, "avgFiveSalary", 240000.0),
            Map.of("majorName", "电子信息类", "majorCode", "A7",
                "matchReason", "综合志愿表与个人测评信息推荐",
                "careers", List.of("电力工程师", "技术员", "电气工程师", "电工"),
                "employmentRate", "86%-92%",
                "avgSalary", 84000.0, "avgThreeSalary", 120000.0, "avgFiveSalary", 180000.0),
            Map.of("majorName", "临床医学", "majorCode", "B1",
                "matchReason", "综合志愿表与个人测评信息推荐",
                "careers", List.of("临床医师", "医学研究员", "公共卫生", "医药代表"),
                "employmentRate", "92%-98%",
                "avgSalary", 120000.0, "avgThreeSalary", 216000.0, "avgFiveSalary", 300000.0)
        )));

        // strategy_guide (Card 4)
        ctx.put("strategyGuide", Map.of(
            "principles", List.of("冲稳保梯度合理搭配"),
            "commonErrors", List.of("只填报冲刺档志愿"),
            "provincialNote", "广东考生实行\"院校专业组\"填报模式，最多可填报45个志愿，该批次建议服从专业调剂以降低退档风险"));

        // recommendation (Card 11)
        ctx.put("recommendation", Map.of(
            "rush", Map.of("universityName", "中山大学", "majorName", "计算机科学与技术",
                "majorCode", "080901", "enrollmentCode", "10558",
                "admissionRate", 0.25, "minRank", 1500,
                "comment", "近三年最低录取位次约1500名，与考生位次25000名有较大差距，属于合理冲刺范围"),
            "steady", Map.of("universityName", "深圳大学", "majorName", "软件工程",
                "majorCode", "080902", "enrollmentCode", "10590",
                "admissionRate", 0.72, "minRank", 22000,
                "comment", "近三年最低录取位次约22000名，与考生位次25000名接近，录取概率较高"),
            "safety", Map.of("universityName", "广州大学", "majorName", "数据科学与大数据技术",
                "majorCode", "080910", "enrollmentCode", "11078",
                "admissionRate", 0.95, "minRank", 35000,
                "comment", "近三年最低录取位次约35000名，远高于考生位次25000名，录取非常稳妥")
        ));

        return ctx;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> buildMockAiOutput() {
        Map<String, Object> ai = new LinkedHashMap<>();

        // Agent1: 合理性诊断
        ai.put("overallEvaluation", "该生志愿表整体质量较好。冲稳保梯度基本合理：3个冲刺志愿均为广东省内优质院校但录取难度较高，3个稳妥志愿定位准确与成绩匹配度高，2个保底志愿覆盖充分。总体填报策略偏向保守但安全性较高。");

        Map<String, Object> rc = new LinkedHashMap<>();
        rc.put("subjectMatch", "匹配，选科为物化生组合，覆盖了计算机类、电子信息类、自动化、临床医学等目标专业的选考要求，专业选择面广");
        rc.put("tierReasonable", "合理，设置了3冲3稳2保的梯度结构，冲刺院校集中在省内985/211层次，稳妥院校以省重点为主，保底志愿确保了录取安全性");
        rc.put("lackSafeVolunteer", "安全，华南师范大学和广州大学的保底志愿位次要求远低于考生当前位次25000名，录取概率较高");
        rc.put("noAdjustmentSelected", "已勾选，除暨南大学和南方医科大学外其他志愿均勾选了服从调剂，降低了退档风险");
        rc.put("majorFocused", "聚焦，专业选择集中在计算机类和电子信息类方向，辅以临床医学作为备选，专业方向明确");
        rc.put("tooConcentratedRegion", "分散，全部志愿集中在广东省内院校，虽有利于省内招生名额优势但缺少省外备选方案");
        rc.put("detail", "该生志愿表体现了清晰的填报思路：以计算机/电子信息类专业为核心目标，利用物理类选科优势覆盖工科专业的选考要求。冲稳保梯度结构完整，专业方向聚焦有利于未来职业发展。主要风险点在于地域高度集中在广东省内，如果省内竞争超预期可能影响录取结果，建议考虑适当增加1-2所省外院校作为备选。");
        ai.put("rationalityCheck", rc);

        Map<String, Object> bi = new LinkedHashMap<>();
        bi.put("batchName", "本科批");
        bi.put("admissionRule", "院校专业组平行志愿投档模式，45个志愿");
        bi.put("suggestion", "该批次实行平行志愿投档，遵循'分数优先、遵循志愿'原则。建议将心仪院校放在靠前位置，充分利用45个志愿名额扩大选择面。");
        ai.put("batchInfo", bi);

        Map<String, Object> sr = new LinkedHashMap<>();
        sr.put("totalScore", 600);
        sr.put("rankInProvince", 25000);
        sr.put("levelEvaluation", "该生在广东省物理类考生中处于中上水平。600分的成绩约为全省排名25000名，可冲击省内985/211院校但竞争激烈。稳妥定位在省重点院校层次，该位次对应的录取把握较大。");
        sr.put("subjectType", "物理类");
        sr.put("defeatedRate", "85%");
        ai.put("scoreRankAnalysis", sr);

        // Agent2: 就业市场 — 基于 data-asset recommend_majors 数据
        ai.put("majorEmploymentAnalysis", "计算机科学与技术、软件工程、人工智能等专业的就业前景持续看好。随着数字化转型加速，IT行业对技术人才的需求保持旺盛增长。\n\n电子信息工程和自动化专业在智能制造、新能源等领域有广阔发展空间，就业率稳定在92%以上。\n\n临床医学和口腔医学属于长线投资型专业，虽然学习周期较长但职业稳定性极高，收入水平随经验积累显著提升。");

        List<Map<String, Object>> majors = new ArrayList<>();
        Map<String, Object> m1 = new LinkedHashMap<>();
        m1.put("majorName", "计算机类"); m1.put("majorCode", "A6");
        m1.put("matchReason", "与感兴趣学科方向相关；契合职业理想");
        m1.put("careers", List.of("软件工程师", "WEB前端开发", "软件测试", "IT技术支持"));
        m1.put("employmentRate", "88%-94%");
        m1.put("avgSalary", 96000.0); m1.put("avgThreeSalary", 144000.0); m1.put("avgFiveSalary", 240000.0);
        majors.add(m1);
        Map<String, Object> m2 = new LinkedHashMap<>();
        m2.put("majorName", "电子信息类"); m2.put("majorCode", "A7");
        m2.put("matchReason", "综合志愿表与个人测评信息推荐");
        m2.put("careers", List.of("电力工程师", "技术员", "电气工程师", "电工"));
        m2.put("employmentRate", "86%-92%");
        m2.put("avgSalary", 84000.0); m2.put("avgThreeSalary", 120000.0); m2.put("avgFiveSalary", 180000.0);
        majors.add(m2);
        Map<String, Object> m3 = new LinkedHashMap<>();
        m3.put("majorName", "临床医学"); m3.put("majorCode", "B1");
        m3.put("matchReason", "综合志愿表与个人测评信息推荐");
        m3.put("careers", List.of("临床医师", "医学研究员", "公共卫生", "医药代表"));
        m3.put("employmentRate", "92%-98%");
        m3.put("avgSalary", 120000.0); m3.put("avgThreeSalary", 216000.0); m3.put("avgFiveSalary", 300000.0);
        majors.add(m3);
        ai.put("recommendMajors", Map.of("majors", majors));

        Map<String, Object> et = new LinkedHashMap<>();
        et.put("overallTrend", "整体呈现向AI及大模型方向倾斜的趋势，传统IT运维岗位需求有所收缩。建议考生关注AI、数据科学等前沿方向。");
        ai.put("employmentTrend", et);

        List<Map<String, Object>> indList = new ArrayList<>();
        indList.add(Map.of("industryName", "互联网/IT", "proportion", 35));
        indList.add(Map.of("industryName", "金融科技", "proportion", 20));
        indList.add(Map.of("industryName", "智能制造", "proportion", 15));
        indList.add(Map.of("industryName", "教育科研", "proportion", 12));
        indList.add(Map.of("industryName", "医疗健康", "proportion", 10));
        indList.add(Map.of("industryName", "其他", "proportion", 8));
        ai.put("industryDistributionList", indList);

        List<Map<String, Object>> posList = new ArrayList<>();
        posList.add(Map.of("positionName", "软件工程师", "feature", "需求量大"));
        posList.add(Map.of("positionName", "AI算法工程师", "feature", "薪资领先"));
        posList.add(Map.of("positionName", "数据分析师", "feature", "跨行业适用"));
        posList.add(Map.of("positionName", "嵌入式工程师", "feature", "稳定性强"));
        posList.add(Map.of("positionName", "产品经理", "feature", "发展空间大"));
        posList.add(Map.of("positionName", "临床医生", "feature", "社会地位高"));
        ai.put("suitablePositions", posList);

        // Agent3: 推荐总结
        List<Map<String, Object>> admissionTrendList = new ArrayList<>();
        Map<String, Object> a1 = new LinkedHashMap<>();
        a1.put("universityName", "中山大学");
        a1.put("rankTrends", List.of(Map.of("year", 2024, "rank", 18000), Map.of("year", 2023, "rank", 19000), Map.of("year", 2022, "rank", 20000)));
        a1.put("analysis", "中山大学计算机类专业近三年录取位次持续上升，竞争加剧。该生位次25000名超出录取区间，建议作为冲刺目标。");
        admissionTrendList.add(a1);
        Map<String, Object> a2 = new LinkedHashMap<>();
        a2.put("universityName", "华南理工大学");
        a2.put("rankTrends", List.of(Map.of("year", 2024, "rank", 21000), Map.of("year", 2023, "rank", 22000), Map.of("year", 2022, "rank", 23000)));
        a2.put("analysis", "华南理工大学自动化专业近三年录取位次稳定，该生位次25000名处于录取边缘，需要冲一冲。");
        admissionTrendList.add(a2);
        Map<String, Object> a3 = new LinkedHashMap<>();
        a3.put("universityName", "深圳大学");
        a3.put("rankTrends", List.of(Map.of("year", 2024, "rank", 22000), Map.of("year", 2023, "rank", 23500), Map.of("year", 2022, "rank", 24000)));
        a3.put("analysis", "深圳大学计算机类专业近三年录取位次呈小幅上升趋势，从24000名上升至22000名。该生位次25000名处于录取边界，需要冲一冲。");
        admissionTrendList.add(a3);
        ai.put("admissionTrendList", admissionTrendList);

        Map<String, Object> rv = new LinkedHashMap<>();
        rv.put("volunteerCode", "201");
        rv.put("universityName", "深圳大学");
        rv.put("majorName", "计算机科学与技术");
        rv.put("admissionRate", 0.72);
        rv.put("comment", "深圳大学计算机学科近年来发展迅速，腾讯等头部企业校招重点院校。该生位次虽略低于近三年录取中位数，但招生计划有小幅增加，录取概率达到72%，是性价比较高的选择。");
        ai.put("recommendedVolunteer", rv);

        Map<String, Object> ca = new LinkedHashMap<>();
        ca.put("totalScore", 600);
        ca.put("rankInProvince", 25000);
        ca.put("overallSummary", "综合来看，李华同学的志愿表填报策略合理，冲稳保梯度清晰，专业方向明确聚焦在计算机/电子信息等热门工科领域。广东省内院校资源丰富，建议保持当前志愿结构的同时，考虑增加1-2所省外同层次院校以分散地域风险。");
        ca.put("suggestions", "保持现有冲稳保梯度结构;适当增加1-2所省外院校分散地域集中风险;重点关注深圳大学和广东工业大学的招生计划变动;暨南大学临床医学建议勾选调剂以降低退档风险;利用剩余志愿名额补充新兴交叉学科专业");
        ai.put("conclusionAdvice", ca);

        // Meta
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("rationality", "OK");
        meta.put("employment", "OK");
        meta.put("recommend", "OK");
        meta.put("overall", "OK");
        ai.put("meta", meta);

        // 生成 3 张图表 PNG → base64 (data-asset recommend_majors 格式)
        ai.put("chart_salary_png", com.fkw.reportengine.render.ChartRenderer.renderSalaryTrend(majors));
        ai.put("chart_employment_png", com.fkw.reportengine.render.ChartRenderer.renderEmploymentTrend(majors));
        ai.put("chart_admission_png", com.fkw.reportengine.render.ChartRenderer.renderAdmissionTrend(admissionTrendList));

        return ai;
    }

    static String loadTemplate() throws IOException {
        // 尝试从 V13 SQL 中提取模板 (已部署), 否则使用内联简化版
        try {
            String sqlContent = Files.readString(java.nio.file.Path.of(
                "report-engine/src/main/resources/db/migration/common/V13__zhiyuan_e1_old_style.sql"));
            int start = sqlContent.indexOf("html_content = '") + 16;
            int end = sqlContent.indexOf("',", start);
            if (start > 15 && end > start) {
                String raw = sqlContent.substring(start, end);
                // 还原 SQL 字符串中的转义单引号 ''
                String template = raw.replace("''", "'");
                System.out.println("从 V13 加载模板: " + template.length() + " chars");
                return template;
            }
        } catch (Exception e) {
            System.out.println("无法加载 V13 模板: " + e.getMessage() + ", 使用内联模板");
        }
        return buildInlineTemplate();
    }

    static String buildInlineTemplate() {
        return """
            <!DOCTYPE html><html><head><meta charset="UTF-8"><title>${reportTitle!"志愿诊断报告"}</title>
            <style>body{font-family:sans-serif;padding:20px;background:#EDF2FB}
            .card{background:#fff;border-radius:8px;padding:16px;margin-bottom:12px;page-break-inside:avoid}
            .card-hd{font-size:16px;font-weight:700;color:#333;border-left:4px solid #4C6DE9;padding-left:10px;margin-bottom:12px}
            .hero{background:linear-gradient(180deg,#4C6DE9,#6B8AF0);color:#fff;padding:24px;border-radius:0 0 12px 12px;margin-bottom:16px}
            .hero-title{font-size:24px;font-weight:700}.hero-info{font-size:14px;opacity:0.85;margin-top:8px}
            .badge-ok{color:#1FB780;font-weight:700}.badge-risk{color:#F2994A;font-weight:700}
            .chk-table{display:table;width:100%}.chk-item{display:table-row}
            .chk-icon{display:table-cell;width:24px;font-size:16px;padding:4px 0;vertical-align:top}
            .chk-text{display:table-cell;font-size:14px;color:#333;padding:4px 0}
            .prog-row{margin-bottom:12px}.prog-name{font-size:13px;color:#333;font-weight:700}
            .prog-val{font-size:14px;color:#4C6DE9;font-weight:700;float:right}
            .prog-track{width:100%;height:6px;background:#EDF2FB;border-radius:3px;overflow:hidden;margin-top:4px}
            .prog-fill{height:100%;background:#4C6DE9;border-radius:3px}
            .ind-row{display:table;width:100%;margin-bottom:10px}
            .ind-name{display:table-cell;width:100px;font-size:13px;color:#333;font-weight:700}
            .ind-bar{display:table-cell;padding:0 10px}.ind-pct{display:table-cell;width:60px;text-align:right;font-size:14px;color:#4C6DE9;font-weight:700}
            .pos-grid{display:table;width:100%}.pos-cell{display:table-cell;width:48%;padding:10px;background:#F8F9FA;border-radius:6px}
            .pos-name{font-size:14px;color:#333;font-weight:700}.pos-tag{font-size:12px;color:#4C6DE9}
            .rec-box{background:#F6F7FE;padding:12px;border-radius:8px;margin-bottom:10px}.rec-title{font-size:18px;font-weight:700}
            .rec-major{font-size:12px;color:#4C6DE9}.prob-hl{color:#4C6DE9}
            .trend-simple{display:table;width:100%}.trend-row{display:table-row}.trend-yr{display:table-cell;font-size:13px;color:#333;font-weight:700;padding:4px 0}
            .trend-rk{display:table-cell;text-align:right;font-size:14px;color:#4C6DE9;font-weight:700}
            .sug-item{margin-bottom:4px;font-size:14px;color:#3D3D3D}.sug-dot{color:#4C6DE9;font-weight:700}
            .ft{text-align:center;font-size:11px;color:#94a3b8;margin-top:20px;padding-top:12px;border-top:1px solid #e2e8f0}
            .spc{height:40px}.sub-t{font-size:12px;color:#8E8E8E;margin-bottom:8px}
            .fallback-card{background:#fff;padding:20px;margin-bottom:12px;text-align:center;color:#94a3b8}.fallback-table{width:100%;border-collapse:collapse}
            .fallback-table th{background:#f1f5f9;padding:6px 10px;font-size:12px;text-align:left;border-bottom:1px solid #e2e8f0}
            .fallback-table td{padding:6px 10px;font-size:12px;border-bottom:1px solid #e2e8f0}
            </style></head><body><div class="page">
            <#-- HERO -->
            <div class="hero"><div class="hero-title">志愿填报解读</div><div class="hero-info">${student.province!""}/${student.subjectCombination!""}/${student.totalScore!""}分/${student.rank!""}</div></div>
            <#if ai??>
            <#assign hasRationality=ai.meta.rationality=="OK">
            <#if hasRationality>
            <div class="card"><div class="card-hd">填报合理性解读</div><p style="padding:0 12px 12px">${ai.overallEvaluation!""}</p></div>
            <#if ai.rationalityCheck??><#assign rc=ai.rationalityCheck>
            <#function isOk expected text><#local kw=(text!"")?split("[，,]","r")?first?trim><#return kw==expected></#function>
            <div class="card"><div class="card-hd">填报合理性6条</div><div style="padding:0 12px 12px"><div class="chk-table">
            <#list ["subjectMatch","tierReasonable","lackSafeVolunteer","noAdjustmentSelected","majorFocused","tooConcentratedRegion"] as k>
            <#assign words={"subjectMatch":"匹配","tierReasonable":"合理","lackSafeVolunteer":"安全","noAdjustmentSelected":"已勾选","majorFocused":"聚焦","tooConcentratedRegion":"分散"}>
            <#if rc[k]??><div class="chk-item"><div class="chk-icon">${isOk(words[k],rc[k])?then("✅","❌")}</div><div class="chk-text">${rc[k]}</div></div></#if>
            </#list></div></div></div></#if>
            <#if ai.scoreRankAnalysis??><#assign sr=ai.scoreRankAnalysis>
            <div class="card"><div class="card-hd">成绩位次解读</div><div style="padding:0 12px 12px"><p>高考总分 <b style="color:#4C6DE9;font-size:20px">${sr.totalScore!""}</b> 分，全省排位 <b style="color:#4C6DE9;font-size:20px">${sr.rankInProvince!""}</b> 名</p><p>${sr.levelEvaluation!""}</p></div></div></#if>
            <#if ai.batchInfo??><#assign bi=ai.batchInfo>
            <div class="card"><div class="card-hd">填报批次解读</div><div style="padding:0 12px 12px"><p>本次填报集中在${bi.batchName!""}。该批次实行${bi.admissionRule!""}。${bi.suggestion!""}</p></div></div></#if>
            </#if>

            <#assign hasEmployment=ai.meta.employment=="OK">
            <#if hasEmployment>
            <#if ai.majorEmploymentAnalysis??><div class="card"><div class="card-hd">专业与就业解读</div><div style="padding:0 12px 12px"><#list (ai.majorEmploymentAnalysis!"")?split("\n") as para><#if para?trim?length gt 0><p>${para?trim}</p></#if></#list></div></div></#if>
            <#if ai.salaryTrend??><#assign st=ai.salaryTrend><#function num v><#return (v!"0")?replace("[^0-9.]","","r")?number></#function>
            <#assign n1=num(st.entryLevelSalary!"0")><#assign n2=num(st.salaryAfter2Year!"0")><#assign n3=num(st.salaryAfter5Years!"0")>
            <#assign mm=[n1,n2,n3]?filter(x->x>0)><#assign maxN=(mm?size gt 0)?then(mm?max,1)>
            <div class="card"><div class="card-hd">薪酬趋势</div><div style="padding:0 12px 12px"><div class="sub-t">近五年薪酬增长曲线</div>
            <div class="prog-row"><span class="prog-name">应届起薪</span><span class="prog-val">${st.entryLevelSalary!"-"}</span><div class="prog-track"><div class="prog-fill" style="width:${(n1/maxN*100)?round}%"></div></div></div>
            <div class="prog-row"><span class="prog-name">毕业三年</span><span class="prog-val">${st.salaryAfter2Year!"-"}</span><div class="prog-track"><div class="prog-fill" style="width:${(n2/maxN*100)?round}%"></div></div></div>
            <div class="prog-row"><span class="prog-name">毕业五年</span><span class="prog-val">${st.salaryAfter5Years!"-"}</span><div class="prog-track"><div class="prog-fill" style="width:${(n3/maxN*100)?round}%"></div></div></div></div></div></#if>
            <#if ai.employmentTrend??><#assign et=ai.employmentTrend>
            <#assign trs=[et.trend1]+(et.trend2??)?then([et.trend2],[])+(et.trend3??)?then([et.trend3],[])>
            <div class="card"><div class="card-hd">就业趋势</div><div style="padding:0 12px 12px"><div class="sub-t">行业招聘热度需求</div>
            <#list trs as t><div class="prog-row"><span class="prog-name">${t.field!"-"}</span><span class="prog-val">${t.growthRate!"0"}%</span><div class="prog-track"><div class="prog-fill" style="width:${((t.growthRate!"0")?number/50*100)?round}%"></div></div></div></#list></div></div></#if>
            <#if ai.industryDistributionList?? && (ai.industryDistributionList?size gt 0)>
            <div class="card"><div class="card-hd">就业行业分布</div><div style="padding:0 12px 12px"><#list ai.industryDistributionList as ind>
            <div class="ind-row"><span class="ind-name">${ind.industryName!""}</span><span class="ind-bar"><div class="prog-track"><div class="prog-fill" style="width:${ind.proportion!"0"}%"></div></div></span><span class="ind-pct">${ind.proportion!"0"}%</span></div></#list></div></div></#if>
            <#if ai.suitablePositions?? && (ai.suitablePositions?size gt 0)>
            <div class="card"><div class="card-hd">适合职位</div><div style="padding:0 12px 12px"><#list ai.suitablePositions?chunk(2) as pair><div class="pos-grid"><#list pair as pos><div class="pos-cell"><div class="pos-name">${pos.positionName!""}</div><div class="pos-tag">${pos.feature!""}</div></div></#list></div></#list></div></div></#if>
            </#if>

            <#assign hasRecommend=ai.meta.recommend=="OK">
            <#if hasRecommend>
            <#if ai.admissionTrendAnalysis??><#assign ata=ai.admissionTrendAnalysis>
            <div class="card"><div class="card-hd">录取趋势解读</div><div style="padding:0 12px 12px"><div class="sub-t">目标院校三年录取走势</div>
            <#if ata.rankTrends?? && (ata.rankTrends?size gt 0)><div class="trend-simple"><#list ata.rankTrends as t><div class="trend-row"><span class="trend-yr">${t.year!""}年</span><span class="trend-rk">${t.rank!""}名</span></div></#list></div></#if>
            <p class="sub-t">${ata.analysis!""}</p></div></div></#if>
            <#if ai.recommendedVolunteer??><#assign rv=ai.recommendedVolunteer>
            <div class="card"><div class="card-hd">最有机会投档志愿</div><div style="padding:0 12px 12px"><div class="rec-box"><div class="rec-title">${rv.universityName!"-"}</div><div class="rec-major">专业：${rv.majorName!"-"}</div></div>
            <p>录取概率高达 <span class="prob-hl"><#assign ar=rv.admissionRate!"0"?number><#if ar lt 1>${(ar*100)?round}<#else>${ar}</#if>%</span>。${rv.comment!""}</p></div></div></#if>
            <#if ai.conclusionAdvice??><#assign ca=ai.conclusionAdvice>
            <div class="card"><div class="card-hd">总结</div><div style="padding:0 12px 12px"><p>${ca.overallSummary!""}</p>
            <#if ca.suggestions??><#list (ca.suggestions!"")?split(";","r") as s><#if s?trim?length gt 0><div class="sug-item"><span class="sug-dot">•</span>${s?trim}</div></#if></#list></#if></div></div></#if>
            </#if>
            </#if>
            <div class="spc"></div><div class="ft"><p>本报告由点点升学系统生成 | 数据来源：学校录入系统</p><p style="font-style:italic">报告中AI分析内容仅供参考，实际志愿填报请以官方发布为准</p></div>
            </div></body></html>""";
    }

    static String render(Configuration cfg, String name, String source, Map<String, Object> data)
            throws IOException, TemplateException {
        StringTemplateLoader loader = new StringTemplateLoader();
        loader.putTemplate(name, source);
        cfg.setTemplateLoader(loader);
        Template t = cfg.getTemplate(name);
        java.io.StringWriter sw = new java.io.StringWriter();
        t.process(data, sw);
        return sw.toString();
    }

    static String buildFallbackHtml(Map<String, Object> ctx) {
        @SuppressWarnings("unchecked")
        var student = (Map<String, Object>) ctx.get("student");
        @SuppressWarnings("unchecked")
        var aspirations = (List<Map<String, Object>>) ctx.get("aspirations");

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>志愿数据速览</title>");
        sb.append("<style>body{font-family:sans-serif;padding:20px}.card{background:#fff;border-radius:8px;padding:16px;margin-bottom:12px}");
        sb.append("table{width:100%;border-collapse:collapse}th{background:#f1f5f9;padding:8px;text-align:left}");
        sb.append("td{padding:8px;border-bottom:1px solid #e2e8f0}</style></head><body>");
        sb.append("<h1>志愿填报数据速览</h1><p>").append(student.get("name")).append(" | ")
          .append(student.get("totalScore")).append("分 | 位次").append(student.get("rank")).append("</p>");
        sb.append("<table><tr><th>序号</th><th>院校</th><th>类型</th><th>专业</th><th>调剂</th></tr>");
        for (int i = 0; i < aspirations.size(); i++) {
            var a = aspirations.get(i);
            sb.append("<tr><td>").append(i+1).append("</td><td>").append(a.get("universityName"))
              .append("</td><td>").append(a.get("cwbType")).append("</td><td>")
              .append(a.get("majors")).append("</td><td>")
              .append("true".equals(a.get("isAdjust")) ? "是" : "否").append("</td></tr>");
        }
        sb.append("</table><p style='color:#94a3b8;font-size:12px'>AI分析暂不可用，以上为原始志愿数据</p></body></html>");
        return sb.toString();
    }
}
