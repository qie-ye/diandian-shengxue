package com.fkw.reportengine.datasource;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * BUILTIN数据源适配器
 * 
 * 内置函数适配器，提供无需外部调用的常用函数：
 * - getCurrentDate: 获取当前日期
 * - getCurrentDateTime: 获取当前日期时间
 * - formatNumber: 格式化数字
 * - demoStudent: 演示学生数据（开发测试用）
 * - demoScores: 演示成绩数据（开发测试用）
 */
@Slf4j
@Component
public class BuiltinFunctionAdapter implements DataSourceAdapter {

    // DateTimeFormatter线程安全，可复用（避免每次创建新实例）
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Map<String, Function<Map<String, Object>, Object>> functions = new HashMap<>();

    public BuiltinFunctionAdapter() {
        registerFunctions();
    }

    @Override
    public String getType() {
        return "BUILTIN";
    }

    @Override
    public int getPriority() {
        return 100; // 高优先级
    }

    @Override
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
        return Mono.fromCallable(() -> doFetch(config, params));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> doFetch(Map<String, Object> config, Map<String, Object> params) {
        String functionName = (String) config.get("function");
        String resultKey = (String) config.getOrDefault("resultKey", "result");

        Function<Map<String, Object>, Object> func = functions.get(functionName);
        if (func == null) {
            log.error("[BUILTIN] 未知函数: {}", functionName);
            return Map.of(resultKey, null);
        }

        try {
            Object result = func.apply(params);
            return Map.of(resultKey, result);
        } catch (Exception e) {
            log.error("[BUILTIN] 函数执行失败: function={}, error={}", functionName, e.getMessage());
            return Map.of(resultKey, null);
        }
    }

    private void registerFunctions() {
        // getCurrentDate: 返回当前日期字符串
        functions.put("getCurrentDate", params ->
            LocalDateTime.now().format(DATE_FMT));

        // getCurrentDateTime: 返回当前日期时间字符串
        functions.put("getCurrentDateTime", params ->
            LocalDateTime.now().format(DATETIME_FMT));

        // formatNumber: 格式化数字
        functions.put("formatNumber", params -> {
            Number number = (Number) params.get("number");
            String pattern = (String) params.getOrDefault("pattern", "#,##0.00");
            if (number == null) return null;
            return String.format(pattern.replace("#,##0", "%,.0f").replace("0.00", ".2f"), number.doubleValue());
        });

        // demoStudent: 演示学生数据（开发测试用）
        functions.put("demoStudent", params -> {
            Map<String, Object> student = new HashMap<>();
            student.put("name", "张同学");
            student.put("schoolName", "长沙一中");
            student.put("province", "湖南");
            student.put("grade", 12);
            student.put("subjectCombination", "物理+化学+生物");
            student.put("totalScore", 612);
            student.put("rank", 12500);
            return student;
        });

        // demoScores: 演示成绩数据（开发测试用）
        functions.put("demoScores", params -> {
            java.util.List<Map<String, Object>> scores = new java.util.ArrayList<>();
            
            Map<String, Object> score1 = new HashMap<>();
            score1.put("examType", "一模");
            score1.put("examDate", "2026-03-15");
            score1.put("totalScore", 598);
            score1.put("schoolRank", 45);
            scores.add(score1);
            
            Map<String, Object> score2 = new HashMap<>();
            score2.put("examType", "二模");
            score2.put("examDate", "2026-04-20");
            score2.put("totalScore", 612);
            score2.put("schoolRank", 32);
            scores.add(score2);
            
            Map<String, Object> score3 = new HashMap<>();
            score3.put("examType", "三模");
            score3.put("examDate", "2026-05-25");
            score3.put("totalScore", 625);
            score3.put("schoolRank", 28);
            scores.add(score3);
            
            return scores;
        });

        // demoRecommendList: 演示冲稳保推荐（测试用，模拟data-asset输出）
        functions.put("demoRecommendList", params -> {
            java.util.List<Map<String, Object>> list = new java.util.ArrayList<>();
            list.add(Map.of("name","中南大学","location","长沙","tier","冲刺","level","985/211/双一流","probability","35","reason","近3年最低排名10500-11500，该生12500名有冲刺空间"));
            list.add(Map.of("name","湖南大学","location","长沙","tier","冲刺","level","985/211/双一流","probability","40","reason","近年排名稳定在11500-12500区间"));
            list.add(Map.of("name","湖南师范大学","location","长沙","tier","稳妥","level","211/双一流","probability","65","reason","历年最低排名13000-15000，该生优势明显"));
            list.add(Map.of("name","湘潭大学","location","湘潭","tier","稳妥","level","双一流","probability","80","reason","排名要求15000-17000，录取概率高"));
            list.add(Map.of("name","长沙理工大学","location","长沙","tier","保底","level","省重点","probability","95","reason","排名18000+即可录取，绝对安全"));
            list.add(Map.of("name","湖南科技大学","location","湘潭","tier","保底","level","省重点","probability","98","reason","保底首选，确保有学可上"));
            return list;
        });

        // demoGradient: 演示梯度评估（测试用）
        functions.put("demoGradient", params -> Map.of(
            "rushRatio","2所/6所(33%)，冲刺比例合理",
            "stableRatio","2所/6所(33%)，稳妥数量充足",
            "safetyRatio","2所/6所(33%)，保底充分",
            "gapAnalysis","冲刺11000-12500名，稳妥13000-17000名，保底18000+，梯度间距合理",
            "slipRisk","存在滑档风险：冲刺院校均要求11000+排名，建议增加1所12000-12500名的稳妥院校",
            "suggestions","建议调整为冲刺1所+稳妥3所+保底2所，降低滑档风险"
        ));

        // demoStrategy: 演示填报策略（测试用）
        functions.put("demoStrategy", params -> Map.of(
            "principles", java.util.List.of(
                "冲稳保比例建议2:3:1，冲刺不宜超过总志愿数的1/3",
                "湖南省实行院校专业组模式，45个志愿充分用好",
                "物理类考生专业选择面广，建议优先专业匹配度",
                "地域因素：省内院校竞争更激烈，省外同层次院校性价比可能更高"),
            "commonErrors", java.util.List.of(
                "只看排名忽视招生章程：部分院校有单科要求或体检限制",
                "志愿间距过小：6所院校全挤在2000名内，一损俱损",
                "全部填报热门专业：计算机、临床医学竞争激烈，如非高分慎报",
                "忽视调剂风险：不服从调剂可能被退档"),
            "provincialNote","湖南省3+1+2模式，45个院校专业组志愿，每志愿6专业。充分利用志愿数，合理搭配冲稳保。"
        ));

        // demoProbability: 演示录取概率（测试用）
        functions.put("demoProbability", params -> Map.of(
            "rushProbability","冲刺层35-40%，有风险但值得尝试",
            "stableProbability","稳妥层65-80%，大概率录取",
            "safetyProbability","保底层95-98%，基本确保录取",
            "slipRisk","中等：冲刺志愿占比33%，需确保稳妥层兜底",
            "adjustmentRisk","中等：如填报热门专业，存在调剂可能",
            "rejectionRisk","低：保底层录取概率极高，基本无退档风险",
            "countermeasures","1.增加1所12000名左右的稳妥院校 2.冲刺院校选择服从调剂 3.重点关注招生章程特殊要求"
        ));
    }
}
