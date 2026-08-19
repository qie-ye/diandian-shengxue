package com.fkw.reportengine.render;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内联 SVG 折线图装配器 — Java 端预计算坐标（openhtmltopdf 不支持 JS/复杂 SVG）
 *
 * 输出结构（放入 ai map，供 FreeMarker 直接遍历）：
 * {
 *   yTicks:  [{y:150, label:"10k"}, ...],
 *   xLabels: [{x:150, label:"应届起薪"}, ...],
 *   lines:   [{name, color, points:"150,150 370,98 590,34", dots:[{x,y},...]}]
 * }
 *
 * 线数契约：recommendMajors.majors 返回 N 个专业 → 生成 N 条线（N∈[0,3]）。
 * 专业存在即进入 series/legend；数值缺失只影响点值，不丢线。
 * 模型层内部用 Double 区分「真实 0」与「数据缺失 null」，渲染层缺失/0 点统一落底部。
 */
public final class SvgChartAssembler {

    private static final String[] PALETTE = {"#2563eb", "#0ea5e9", "#22c55e", "#f59e0b", "#ef4444"};
    private static final int[] X_POS = {150, 370, 590};

    private SvgChartAssembler() {}

    /**
     * 薪酬趋势图 — 每专业 3 点（应届/三年/五年），viewBox 700x180，y 映射区间 [30,150]
     *
     * @param majors recommendMajors.majors（含 avgSalary/avgThreeSalary/avgFiveSalary，年薪）
     * @return 图模型 Map；majors 为空返回 null
     */
    public static Map<String, Object> salaryChart(List<Map<String, Object>> majors) {
        List<Double[]> series = new ArrayList<>();
        List<String> names = new ArrayList<>();
        double min = Double.MAX_VALUE, max = Double.MIN_VALUE;
        for (Map<String, Object> m : majors) {
            Double[] v = {
                numOrNull(m.get("avgSalary")),
                numOrNull(m.get("avgThreeSalary")),
                numOrNull(m.get("avgFiveSalary"))
            };
            // 专业存在即进入图表（薪资缺失/全 0 不丢线，只影响点值）
            series.add(v);
            names.add(str(m.get("majorName")));
            for (Double x : v) {
                if (x != null && x > 0) { min = Math.min(min, x); max = Math.max(max, x); }
            }
        }
        if (series.isEmpty()) return null;
        // 全部缺失/全 0 时给默认区间，避免除零/空刻度
        if (min == Double.MAX_VALUE) min = 0;
        if (max == Double.MIN_VALUE) max = 10000;

        double lo = Math.floor(min / 10000) * 10000;
        double hi = Math.ceil(max / 10000) * 10000;
        if (hi <= lo) hi = lo + 10000;

        Map<String, Object> chart = baseChart(180, 172);
        chart.put("yTicks", yTicks(lo, hi, 4, 30, 150, v -> fmtK(v)));
        chart.put("xLabels", xLabels(new String[]{"应届起薪", "毕业三年", "毕业五年"}));

        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < series.size(); i++) {
            lines.add(line(names.get(i), PALETTE[i % PALETTE.length], series.get(i), lo, hi, 30, 150));
        }
        chart.put("lines", lines);
        return chart;
    }

    /**
     * 就业趋势图 — 每专业 N 点，viewBox 700x160，y 映射区间 [40,120]
     *
     * <p>优先使用 empRateTrend:[{year,rate}] 逐年级数据；
     * 数据服务未提供时降级使用 employmentRate 单一值合成三年趋势（与 ChartRenderer 行为一致）。
     * 就业率为空/缺失时仍保留该专业（线落底部占位），不丢线。
     *
     * @param majors recommendMajors.majors（含 empRateTrend 或 employmentRate）
     * @return 图模型 Map；majors 为空返回 null
     */
    public static Map<String, Object> employmentChart(List<Map<String, Object>> majors) {
        List<Double[]> series = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<String> yearLabels = new ArrayList<>();
        double min = Double.MAX_VALUE, max = Double.MIN_VALUE;
        for (Map<String, Object> m : majors) {
            Object trend = m.get("empRateTrend");
            if (trend instanceof List<?> tl && !tl.isEmpty()) {
                // 优先：逐年级 empRateTrend
                Double[] v = new Double[tl.size()];
                List<String> years = new ArrayList<>();
                for (int i = 0; i < tl.size(); i++) {
                    if (tl.get(i) instanceof Map<?, ?> t) {
                        v[i] = numOrNull(t.get("rate"));
                        years.add(str(t.get("year")) + "年");
                    }
                }
                if (years.size() > yearLabels.size()) yearLabels = years;
                series.add(v);
                names.add(str(m.get("majorName")));
                for (Double x : v) {
                    if (x != null && x > 0) { min = Math.min(min, x); max = Math.max(max, x); }
                }
            } else {
                // 降级：用 employmentRate 单一值合成三年趋势（current-2, current-1, current）；为空也保留线
                Double currentRate = parseEmploymentRateOrNull(m.get("employmentRate"));
                Double[] v = {
                    currentRate != null ? Math.max(0, currentRate - 2) : null,
                    currentRate != null ? Math.max(0, currentRate - 1) : null,
                    currentRate
                };
                series.add(v);
                names.add(str(m.get("majorName")));
                for (Double x : v) {
                    if (x != null && x > 0) { min = Math.min(min, x); max = Math.max(max, x); }
                }
            }
        }
        if (series.isEmpty()) return null;
        // 全部缺失时给默认区间
        if (min == Double.MAX_VALUE) min = 0;
        if (max == Double.MIN_VALUE) max = 100;

        // 使用 yearLabels（来自 empRateTrend）或默认三年标签
        if (yearLabels.isEmpty()) yearLabels = List.of("2023年", "2024年", "2025年");

        double lo = Math.max(0, Math.floor((min - 2) / 5) * 5);
        double hi = Math.min(100, Math.ceil((max + 2) / 5) * 5);
        if (hi <= lo) hi = lo + 5;

        Map<String, Object> chart = baseChart(160, 150);
        chart.put("yTicks", yTicks(lo, hi, 3, 40, 120, v -> (int) Math.round(v) + "%"));
        chart.put("xLabels", xLabels(yearLabels.toArray(new String[0])));

        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < series.size(); i++) {
            lines.add(line(names.get(i), PALETTE[i % PALETTE.length], series.get(i), lo, hi, 40, 120));
        }
        chart.put("lines", lines);
        return chart;
    }

    private static Map<String, Object> baseChart(int height, int xLabelY) {
        Map<String, Object> chart = new LinkedHashMap<>();
        chart.put("width", 700);
        chart.put("height", height);
        chart.put("xLabelY", xLabelY);
        return chart;
    }

    private static List<Map<String, Object>> yTicks(double lo, double hi, int count, int yTop, int yBottom,
                                                     java.util.function.Function<Double, String> fmt) {
        List<Map<String, Object>> ticks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double value = lo + (hi - lo) * i / (count - 1);
            int y = (int) Math.round(yBottom - (yBottom - yTop) * i / (double) (count - 1));
            Map<String, Object> tick = new LinkedHashMap<>();
            tick.put("y", y);
            tick.put("label", fmt.apply(value));
            ticks.add(tick);
        }
        return ticks;
    }

    private static List<Map<String, Object>> xLabels(String[] labels) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            Map<String, Object> xl = new LinkedHashMap<>();
            xl.put("x", X_POS[i % X_POS.length]);
            xl.put("label", labels[i]);
            result.add(xl);
        }
        return result;
    }

    private static Map<String, Object> line(String name, String color, Double[] values,
                                             double lo, double hi, int yTop, int yBottom) {
        StringBuilder points = new StringBuilder();
        List<Map<String, Object>> dots = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            Double val = values[i];
            // null(缺失) / 真实 0 渲染层均落底部；模型层 values 保留 null 语义可区分
            double v = (val != null && val > 0) ? val : lo;
            int x = X_POS[i % X_POS.length];
            int y = (int) Math.round(yBottom - (v - lo) / (hi - lo) * (yBottom - yTop));
            if (points.length() > 0) points.append(' ');
            points.append(x).append(',').append(y);
            Map<String, Object> dot = new LinkedHashMap<>();
            dot.put("x", x);
            dot.put("y", y);
            dots.add(dot);
        }
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("name", name);
        line.put("color", color);
        line.put("points", points.toString());
        line.put("dots", dots);
        return line;
    }

    /** 数值解析：null/空白/非法 → null（数据缺失），与真实 0 区分 */
    private static Double numOrNull(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.doubleValue();
        String s = o.toString().trim();
        if (s.isEmpty()) return null;
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return null; }
    }

    /** 就业率解析（支持 "60%"、"60-70%" 区间取均值）；null/空白/非法 → null */
    private static Double parseEmploymentRateOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s && !s.isBlank()) {
            String[] parts = s.split("-|~|%");
            double sum = 0;
            int count = 0;
            for (String p : parts) {
                try { sum += Double.parseDouble(p.trim()); count++; } catch (NumberFormatException ignored) {}
            }
            return count > 0 ? sum / count : null;
        }
        return null;
    }

    private static String str(Object o) {
        return o != null ? o.toString() : "";
    }

    private static String fmtK(double yearly) {
        double k = yearly / 1000;
        return k == Math.floor(k) ? String.valueOf((int) k) + "k" : String.format("%.1fk", k);
    }
}
