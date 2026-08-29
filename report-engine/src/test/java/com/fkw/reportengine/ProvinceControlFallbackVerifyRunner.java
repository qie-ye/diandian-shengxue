package com.fkw.reportengine;

import com.fkw.reportengine.appscope.skill.ProvinceRuleService;
import com.fkw.reportengine.datasource.ProvinceControlStaticFallback;
import org.springframework.web.reactive.function.client.WebClient;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 省控线链路验证 Runner（必改①+② 验收）：
 * ① 静态源兜底（ProvinceControlStaticFallback）：省码映射 / 真实拉取 / items 形状 / 缓存；
 * ② 注入映射（ReportGenerationService.mapProvinceControlItems 反射调用）：形状转换 + 卫生过滤 + score_rank 兜底；
 * ③ AI 消费端（ProvinceRuleService.buildProvinceRulePrompt）：注入后的 prompt 片段。
 */
public class ProvinceControlFallbackVerifyRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("==== ① 省码映射 resolveProvinceCode ====");
        for (String p : new String[]{"河北", "河北省", "新疆维吾尔自治区", "北京市", "内蒙古自治区", "香港特别行政区", ""}) {
            System.out.printf("  %-10s -> %s%n", p, ProvinceControlStaticFallback.resolveProvinceCode(p));
        }

        System.out.println("\n==== ② 静态源真实拉取 fetch(河北) ====");
        ProvinceControlStaticFallback fallback = new ProvinceControlStaticFallback(WebClient.builder());
        Map<String, Object> result = fallback.fetch("河北").block(Duration.ofSeconds(8));
        List<Map<String, Object>> items = result == null ? null : (List<Map<String, Object>>) result.get("items");
        System.out.println("  items.size = " + (items == null ? null : items.size()));
        System.out.println("  含2026: " + (items == null ? "-" : items.stream().anyMatch(i -> "2026".equals(i.get("year")))));
        System.out.println("  首条: " + (items == null || items.isEmpty() ? "-" : items.get(0)));
        System.out.println("  2025本科批·物理类: " + items.stream()
                .filter(i -> "2025".equals(i.get("year")) && "本科批".equals(i.get("batchName")) && "物理类".equals(i.get("typeName")))
                .findFirst().orElse(null));
        Map<String, Object> cached = fallback.fetch("河北").block(Duration.ofSeconds(8));
        System.out.println("  二次调用(应命中缓存,不再打外网) items.size = " + ((List<?>) cached.get("items")).size());

        System.out.println("\n==== ③ 双源拼接 mergeAndTrim（真实静态源数据） ====");
        List<Map<String, Object>> sim8084 = List.of(
                Map.of("batch", "14", "batchName", "本科批", "year", "2025", "score", "459", "rank", "224230", "scoreSection", "224230", "diff", "11"),
                Map.of("batch", "14", "batchName", "本科批", "year", "2024", "score", "448", "rank", "207066", "scoreSection", "207066", "diff", "9"));
        List<Map<String, Object>> merged = com.fkw.reportengine.datasource.RemoteHttpAdapter.mergeAndTrim(sim8084, items);
        System.out.println("  模拟8084(2024-2025本科批,无科类) + 静态源(2014-2026全批次) -> 输出 " + merged.size() + " 条:");
        merged.forEach(l -> System.out.println("    " + l));
        boolean ok = merged.stream().allMatch(l -> {
            String bn = String.valueOf(l.get("batchName"));
            int y = Integer.parseInt(String.valueOf(l.get("year")));
            return (bn.equals("本科批") || bn.contains("特殊类型")) && y >= 2024;
        });
        System.out.println("  全部为本科批/专科批/特控线且在2024-2026: " + ok);

        System.out.println("\n==== ④ 注入映射 mapProvinceControlItems（反射调用真实私有方法） ====");
        sun.misc.Unsafe unsafe = unsafe();
        com.fkw.reportengine.service.ReportGenerationService genSvc =
                (com.fkw.reportengine.service.ReportGenerationService) unsafe.allocateInstance(com.fkw.reportengine.service.ReportGenerationService.class);
        Method map = com.fkw.reportengine.service.ReportGenerationService.class
                .getDeclaredMethod("mapProvinceControlItems", Object.class);
        map.setAccessible(true);

        // 3a. 静态源 items（带 typeName）→ 应归一化「物理类」->「物理」，且只保留近 4 年、剔除艺术/体育
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines = (List<Map<String, Object>>) map.invoke(genSvc, items);
        System.out.println("  映射后条数 = " + lines.size());
        lines.forEach(l -> System.out.println("    " + l));
        boolean noArtSport = lines.stream().noneMatch(l -> String.valueOf(l.get("batchName")).startsWith("艺术")
                || String.valueOf(l.get("batchName")).startsWith("体育"));
        System.out.println("  剔除艺术/体育: " + noArtSport + " | 近4年: "
                + lines.stream().allMatch(l -> Integer.parseInt(String.valueOf(l.get("year"))) >= 2023));

        // 3b. 8084 原始 items（无 typeName、含脏行）→ typeName 缺省
        Map<String, Object> raw8084 = new HashMap<>();
        raw8084.put("items", List.of(
                Map.of("batch", "14", "batchName", "本科批", "year", "2025", "score", "459", "rank", "224230", "scoreSection", "224230", "diff", "11"),
                Map.of("batch", "14", "batchName", "本科批", "year", "2025", "score", "477", "rank", "64897", "scoreSection", "64897", "diff", "28"),
                Map.of("batch", "1538", "batchName", "特殊类型招生控制线", "year", "2025", "score", "499", "rank", "162246", "scoreSection", "162246", "diff", "15")));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines8084 = (List<Map<String, Object>>) map.invoke(genSvc, raw8084.get("items"));
        System.out.println("  8084映射后条数 = " + lines8084.size());
        lines8084.forEach(l -> System.out.println("    " + l));

        System.out.println("\n==== ⑤ AI 消费端 buildProvinceRulePrompt（真实方法, 输入=拼接后 provinceControl.items） ====");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> injected = (List<Map<String, Object>>) map.invoke(genSvc, merged);
        Map<String, Object> student = new HashMap<>();
        student.put("provinceControlLines", injected);
        Map<String, Object> dataContext = new HashMap<>();
        dataContext.put("province", "河北");
        dataContext.put("student", student);
        String prompt = new ProvinceRuleService().buildProvinceRulePrompt(dataContext);
        System.out.println("---- prompt 片段 ----");
        System.out.println(prompt);
        System.out.println("----------------------");

        System.out.println("\n==== ⑥ 模板 2.2 新块 FreeMarker 渲染验证（镜像 TemplateRenderer 安全配置） ====");
        String sql = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/resources/db/migration/common/V104__shengxue_G1_control_line_three_years.sql"));
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile(
                "REPLACE\\(html_content,\\s*\\n?'((?:[^'])*)',\\s*\\n?'((?:[^'])*)'\\)").matcher(sql);
        if (!mm.find()) throw new IllegalStateException("V104 未解析到 REPLACE 对");
        String newBlock = mm.group(2);

        freemarker.template.Configuration cfg =
                new freemarker.template.Configuration(freemarker.template.Configuration.VERSION_2_3_34);
        cfg.setTemplateExceptionHandler(freemarker.template.TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setNewBuiltinClassResolver(freemarker.core.TemplateClassResolver.SAFER_RESOLVER);
        cfg.setAPIBuiltinEnabled(false);
        cfg.setNumberFormat("computer");
        cfg.setTagSyntax(freemarker.template.Configuration.AUTO_DETECT_TAG_SYNTAX);
        freemarker.cache.StringTemplateLoader loader = new freemarker.cache.StringTemplateLoader();
        loader.putTemplate("t22", newBlock);
        cfg.setTemplateLoader(loader);

        // (a) 引擎拼接后数据（provinceControl.items，含 2026 静态源补入行）
        Map<String, Object> dmA = new HashMap<>();
        dmA.put("provinceControl", Map.of("items", merged));
        String htmlA = render(cfg, "t22", dmA);
        System.out.println("  (a) 拼接数据: <tr>行数=" + countRows(htmlA)
                + ", 含科类列=" + htmlA.contains(">科类<")
                + ", 含专科批=" + htmlA.contains("专科批")
                + ", 无艺术类=" + !htmlA.contains("艺术类")
                + ", 无2014=" + !htmlA.contains(">2014<")
                + ", sub含近三年=" + htmlA.contains("本省近三年省控线"));

        // (b) score_rank 兜底形状（全年份/全批次/理科文科, 模板侧兜底过滤生效）
        java.util.List<Map<String, Object>> raw = new java.util.ArrayList<>();
        for (int y = 2014; y <= 2026; y++) {
            for (String bn : new String[]{"本科批", "专科批", "艺术类（本科）"}) {
                for (String tn : new String[]{"理科", "文科"}) {
                    raw.add(Map.of("batch", "14", "batchName", bn, "typeName", tn,
                            "year", String.valueOf(y), "score", "500", "rank", "100000"));
                }
            }
        }
        Map<String, Object> dmB = new HashMap<>();
        dmB.put("scoreRank", Map.of("provinceControlLines", raw));
        String htmlB = render(cfg, "t22", dmB);
        System.out.println("  (b) score_rank兜底形状: <tr>行数=" + countRows(htmlB)
                + "（应为 3年×2批次×2科类+表头=13）"
                + ", 无艺术类=" + !htmlB.contains("艺术类")
                + ", 无2014=" + !htmlB.contains(">2014<"));

        System.out.println("\n==== ⑦ 模板 2.5 新块 FreeMarker 渲染验证（真实数据优先/AI兜底/缺省, V106） ====");
        String sql106 = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/resources/db/migration/common/V106__shengxue_G1_rule_real_data_first.sql"));
        java.util.regex.Matcher mm106 = java.util.regex.Pattern.compile(
                "REPLACE\\(html_content,\\s*\\n?'((?:[^'])*)',\\s*\\n?'((?:[^'])*)'\\)").matcher(sql106);
        if (!mm106.find()) throw new IllegalStateException("V106 未解析到 2.5 卡 REPLACE 对");
        // V106 只替换 5 行 assign 区域；以 SIT 当前 2.14 卡片为底板应用替换后渲染整卡
        String sitBlockV214 = "<#-- 2.5 规则速览 -->\n"
                + "<div class=\"card\"><div class=\"card-header\"><div><div class=\"card-title\">新高考怎么考、怎么招？</div><div class=\"card-sub\">省份考生模式与投档规则</div></div><span class=\"tag tag-info\">已解锁</span></div>\n"
                + "<#assign rt={}>\n"
                + "<#if ai.reportData?? && ai.reportData?is_hash && ai.reportData.ruleTable?? && ai.reportData.ruleTable?is_hash><#assign rt=ai.reportData.ruleTable></#if>\n"
                + mm106.group(1) + "\n"
                + "<div class=\"collapse\"><div class=\"collapse-header\"><span>${(student.enrollArea)!\"本省\"}考生模式与投档规则<#if gkMode?has_content>：<span class=\"rule-badge\">${gkMode}</span></#if></span><span class=\"collapse-hint\">点击展开</span><svg xmlns=\"http://www.w3.org/2000/svg\" width=\"18\" height=\"18\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"2\"><polyline points=\"6 9 12 15 18 9\"/></svg></div>\n"
                + "<div class=\"collapse-body\">\n"
                + "<div class=\"rule-sub\">规则解读</div>\n"
                + "<#if ai.reportData.ruleNote?? && ai.reportData.ruleNote?has_content><p class=\"text-sm mb-12 rule-note\">${ai.reportData.ruleNote}</p><#else><div class=\"degraded\">暂无数据，规则数据接入中。</div></#if>\n"
                + "<div class=\"rule-sub\">规则速览</div>\n"
                + "<table class=\"data-table rule-table\"><thead><tr><th>规则</th><th>一句话讲清</th></tr></thead><tbody>\n"
                + "<tr><td>高考模式</td><td><#if gkMode?has_content>${gkMode}<#else>暂无数据</#if></td></tr>\n"
                + "<tr><td>投档模式</td><td><#if admMode?has_content>${admMode}<#else>暂无数据</#if></td></tr>\n"
                + "<tr><td>志愿数量</td><td><#if aspNum?has_content>最多可填 ${aspNum} 个志愿<#if mjNum?has_content>，每志愿 ${mjNum} 个专业</#if><#else>暂无数据，规则数据接入中</#if></td></tr>\n"
                + "<tr><td>调剂建议</td><td><#if adj?has_content>${adj}<#else>暂无数据</#if></td></tr>\n"
                + "</tbody></table>\n"
                + "<div class=\"rule-footnote\">以省考试院最新公布的填报规则为准</div>\n"
                + "</div></div></div>";
        String newBlock25 = sitBlockV214.replace(mm106.group(1), mm106.group(2));
        if (!newBlock25.contains("<#assign rule={}")) throw new IllegalStateException("V106 替换未生效");
        loader.putTemplate("t25", newBlock25);

        // (a) 真实数据优先：student.provinceRule(8084 解包后 96×1/专业/不可调剂) 在位，即使 AI rt 给出旧口径也以真实数据为准
        Map<String, Object> realRule = Map.of(
                "batch", "本科批", "gkMode", "3+1+2", "admissionMode", "专业",
                "aspirationNum", 96, "majorNum", 1, "isAdjust", false, "province", "河北");
        Map<String, Object> rt = Map.of(
                "gkMode", "3+1+2", "admissionMode", "专业（类）+学校",
                "aspirationNum", "96", "majorNum", "1", "isAdjust", "该模式无专业调剂");
        Map<String, Object> aiA = Map.of("reportData", Map.of(
                "ruleNote", "河北省实行3+1+2模式……",
                "ruleTable", rt));
        Map<String, Object> studentA = new HashMap<>();
        studentA.put("enrollArea", "河北");
        studentA.put("provinceRule", realRule);
        Map<String, Object> dmA2 = new HashMap<>();
        dmA2.put("ai", aiA);
        dmA2.put("student", studentA);
        String htmlC = render(cfg, "t25", dmA2);
        System.out.println("  (a) 真实数据优先: badge=" + (htmlC.contains("rule-badge") && htmlC.contains("3+1+2"))
                + ", 96志愿=" + htmlC.contains("最多可填 96 个志愿")
                + ", 每志愿1专业=" + htmlC.contains("每志愿 1 个专业")
                + ", 投档模式=专业=" + htmlC.contains("专业<")
                + ", callout样式=" + htmlC.contains("rule-note")
                + ", footnote=" + htmlC.contains("以省考试院最新公布的填报规则为准"));

        // (b) 无真实数据 → AI ruleTable 兜底（96×1）
        Map<String, Object> aiB = Map.of("reportData", Map.of(
                "ruleNote", "……",
                "ruleTable", rt));
        Map<String, Object> dmB2 = new HashMap<>();
        dmB2.put("ai", aiB);
        dmB2.put("student", Map.of("enrollArea", "河北"));
        String htmlD = render(cfg, "t25", dmB2);
        System.out.println("  (b) AI兜底: 96志愿=" + htmlD.contains("最多可填 96 个志愿")
                + ", badge=" + htmlD.contains("rule-badge"));

        // (c) 双缺 → 暂无数据（score_rank 错省数据不再兜底）
        Map<String, Object> dmC2 = new HashMap<>();
        dmC2.put("ai", Map.of("reportData", Map.of("ruleNote", "")));
        dmC2.put("student", Map.of("enrollArea", "河北"));
        dmC2.put("scoreRank", Map.of("provinceRule", Map.of(
                "gkMode", "3+1+2", "admissionMode", "院校专业组",
                "aspirationNum", 45, "majorNum", 6, "isAdjust", true)));
        String htmlE = render(cfg, "t25", dmC2);
        System.out.println("  (c) 双缺置空: 暂无数据次数=" + (htmlE.split("暂无数据", -1).length - 1)
                + "（应为4）, 45不出现=" + !htmlE.contains("45")
                + ", 院校专业组不出现=" + !htmlE.contains("院校专业组"));

        System.out.println("\n==== ⑧ injectStudentProvinceRule 解包（反射调用真实私有方法） ====");
        com.fkw.reportengine.service.ReportGenerationService genSvc2 =
                (com.fkw.reportengine.service.ReportGenerationService) unsafe.allocateInstance(com.fkw.reportengine.service.ReportGenerationService.class);
        Method inject = com.fkw.reportengine.service.ReportGenerationService.class
                .getDeclaredMethod("injectStudentProvinceRule", Map.class);
        inject.setAccessible(true);
        // (a) items[专科批, 本科批] → 取本科批主行
        Map<String, Object> ctx1 = new HashMap<>();
        ctx1.put("provinceRule", Map.of("items", java.util.List.of(
                Map.of("batch", "专科批", "gkMode", "3+1+2", "admissionMode", "专业", "aspirationNum", 96, "majorNum", 1, "isAdjust", false),
                Map.of("batch", "本科批", "gkMode", "3+1+2", "admissionMode", "专业", "aspirationNum", 96, "majorNum", 1, "isAdjust", false))));
        Map<String, Object> stu1 = new HashMap<>();
        ctx1.put("student", stu1);
        inject.invoke(genSvc2, ctx1);
        Object injected1 = stu1.get("provinceRule");
        System.out.println("  (a) 本科批主行: " + (injected1 == null ? "未注入!" : ((Map<?, ?>) injected1).get("batch")));
        // (b) items 空数组 → 不注入（即使 scoreRank 有错省数据也不回退）
        Map<String, Object> ctx2 = new HashMap<>();
        ctx2.put("provinceRule", Map.of("items", java.util.List.of()));
        ctx2.put("scoreRank", Map.of("provinceRule", Map.of("batch", "本科批", "aspirationNum", 45)));
        Map<String, Object> stu2 = new HashMap<>();
        ctx2.put("student", stu2);
        inject.invoke(genSvc2, ctx2);
        System.out.println("  (b) 空items不注入且不回退score_rank: " + (stu2.get("provinceRule") == null));

        System.out.println("\nALL VERIFY DONE");
    }

    private static String render(freemarker.template.Configuration cfg, String name, Map<String, Object> dm)
            throws Exception {
        java.io.StringWriter w = new java.io.StringWriter();
        cfg.getTemplate(name).process(dm, w);
        return w.toString();
    }

    private static int countRows(String html) {
        int n = 0;
        for (int i = html.indexOf("<tr>"); i >= 0; i = html.indexOf("<tr>", i + 1)) n++;
        return n;
    }

    private static sun.misc.Unsafe unsafe() throws Exception {
        java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }
}
