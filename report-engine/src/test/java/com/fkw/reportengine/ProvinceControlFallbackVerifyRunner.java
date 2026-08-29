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
        System.out.println("  全部为本科批/特控线且在2024-2026: " + ok);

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

        System.out.println("\nALL VERIFY DONE");
    }

    private static sun.misc.Unsafe unsafe() throws Exception {
        java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }
}
