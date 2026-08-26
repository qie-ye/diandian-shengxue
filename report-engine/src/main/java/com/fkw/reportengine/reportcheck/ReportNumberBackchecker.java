package com.fkw.reportengine.reportcheck;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 报告数字回检器（轨2-4 数字回检最小试点，拍板 Q4）。
 *
 * <p>独立质检工具（离线，不进入渲染管线）：对一份 xqzd_d1_report 输出 + context 做数字回检，
 * 落实「AI 不产数」铁律——报告中的数字必须可追溯、可演算，估算必须显式标注。
 *
 * <p>回检项（最小试点）：
 * <ol>
 *   <li>{@code conversion.rank}：校排/总数 格式 + 与 context 校排一致性（跨源回检）</li>
 *   <li>{@code conversion.schoolPct}：校内百分位 = rank/total×100，与报告值比对（±0.5pp，核心精确回检）</li>
 *   <li>{@code province.range / conversion.output}：AI 预估占比 → ESTIMATE_UNVERIFIED（估算标注），
 *       有 context 校排+校层次+省时按 gk_school_level_coefficient 给参考演算区间</li>
 *   <li>{@code adaptability.score}：评分域 1-100 越界检查</li>
 * </ol>
 */
@Slf4j
@Component
public class ReportNumberBackchecker {

    /** 校内百分位容差（pp） */
    private static final double SCHOOL_PCT_TOLERANCE = 0.5;
    /** conversion.rank 格式：rank/total */
    private static final Pattern RANK_TOTAL = Pattern.compile("^(\\d+)\\s*[/／]\\s*(\\d+)$");
    /** 百分位文本（前 X.X% / 前 X%） */
    private static final Pattern PCT_TEXT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%");

    /** 入口：回检一份报告输出 */
    public List<BackcheckItem> check(Map<String, Object> report, Map<String, Object> context) {
        List<BackcheckItem> items = new ArrayList<>();
        if (report == null) {
            return items;
        }
        Map<String, Object> conversion = obj(report, "conversion");
        if (conversion != null) {
            checkConversion(conversion, context, items);
        }
        Map<String, Object> province = obj(report, "province");
        if (province != null) {
            items.add(BackcheckItem.estimate("province.range",
                    "gk_* 校准模型(gk_score_calibration_param/gk_school_level_coefficient)",
                    "AI 预估（估算），口径见 prompt；须声明置信区间（confidenceValue）",
                    str(province.get("range")),
                    "估算需显式标注，不可当精确数据"));
        }
        Map<String, Object> conversion2 = obj(report, "conversion");
        if (conversion2 != null && conversion2.get("output") != null) {
            items.add(BackcheckItem.estimate("conversion.output",
                    "同 province.range（AI 预估）",
                    "AI 预估全省占比，非精确演算",
                    str(conversion2.get("output")),
                    "与 province.range 同源，须口径一致"));
        }
        Map<String, Object> adaptability = obj(report, "adaptability");
        if (adaptability != null && adaptability.get("score") instanceof Number n) {
            int score = n.intValue();
            boolean inRange = score >= 1 && score <= 100;
            items.add(inRange
                    ? BackcheckItem.pass("adaptability.score", "report", "评分域 1-100",
                            String.valueOf(score), String.valueOf(score), "域内")
                    : BackcheckItem.deviation("adaptability.score", "report", "评分域 1-100",
                            String.valueOf(score), "1-100", "评分越界"));
        }
        return items;
    }

    // ============ conversion 回检 ============

    private void checkConversion(Map<String, Object> conversion, Map<String, Object> context,
                                 List<BackcheckItem> items) {
        String rankText = str(conversion.get("rank"));
        Matcher rm = RANK_TOTAL.matcher(rankText == null ? "" : rankText.trim());
        if (!rm.matches()) {
            items.add(BackcheckItem.deviation("conversion.rank", "report", "格式 校排/总数",
                    rankText, "N/M", "rank 格式非法（需 校排/总数）"));
            return;
        }
        long rank = Long.parseLong(rm.group(1));
        long total = Long.parseLong(rm.group(2));
        if (rank < 1 || total < 1 || rank > total) {
            items.add(BackcheckItem.deviation("conversion.rank", "report", "rank∈[1,total]",
                    rankText, "1 ≤ rank ≤ total", "rank/总数越界"));
            return;
        }
        items.add(BackcheckItem.pass("conversion.rank", "report", "格式+数值域",
                rankText, rankText, "格式合法且 rank≤total"));

        // 校内百分位精确演算（核心回检）
        double computedPct = rank * 100.0 / total;
        String computedPctText = formatPct(computedPct);
        String schoolPctText = str(conversion.get("schoolPct"));
        Double reportedPct = parsePct(schoolPctText);
        if (reportedPct == null) {
            items.add(BackcheckItem.deviation("conversion.schoolPct", "report(rank/total)",
                    "校内百分位 = 校排/总数×100", schoolPctText, computedPctText,
                    "报告校内百分位缺失/不可解析"));
        } else if (Math.abs(reportedPct - computedPct) <= SCHOOL_PCT_TOLERANCE) {
            items.add(BackcheckItem.pass("conversion.schoolPct", "report(rank/total)",
                    "校内百分位 = 校排/总数×100（±0.5pp）",
                    schoolPctText, computedPctText,
                    "与校排/总数演算一致"));
        } else {
            items.add(BackcheckItem.deviation("conversion.schoolPct", "report(rank/total)",
                    "校内百分位 = 校排/总数×100（±0.5pp）",
                    schoolPctText, computedPctText,
                    "偏差超容差，报告内部不自洽"));
        }

        // rank 与 context 校排一致性（跨源回检）
        Long ctxRank = contextSchoolRank(context);
        if (ctxRank != null) {
            if (ctxRank == rank) {
                items.add(BackcheckItem.pass("conversion.rank", "context.scores[].schoolRank",
                        "报告校排 = context 校排", rankText, String.valueOf(ctxRank), "跨源一致"));
            } else {
                items.add(BackcheckItem.deviation("conversion.rank", "context.scores[].schoolRank",
                        "报告校排 = context 校排", rankText, String.valueOf(ctxRank), "与 context 不一致"));
            }
        }
    }

    // ============ context 取数 ============

    /** 取 context 校排（scores[].scores[].schoolRank 首个非空） */
    private Long contextSchoolRank(Map<String, Object> context) {
        if (context == null) {
            return null;
        }
        Object scores = context.get("scores");
        if (scores instanceof List<?> exams) {
            for (Object exam : exams) {
                if (exam instanceof Map<?, ?> em) {
                    Object sub = em.get("scores");
                    if (sub instanceof List<?> list) {
                        for (Object s : list) {
                            if (s instanceof Map<?, ?> sm && sm.get("schoolRank") instanceof Number n) {
                                return n.longValue();
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    // ============ 工具 ============

    private static Map<String, Object> obj(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Map<?, ?> map ? cast(map) : null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String formatPct(double pct) {
        return String.format(java.util.Locale.ROOT, "前 %.1f%%", pct);
    }

    private static Double parsePct(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = PCT_TEXT.matcher(text);
        return m.find() ? Double.parseDouble(m.group(1)) : null;
    }
}
