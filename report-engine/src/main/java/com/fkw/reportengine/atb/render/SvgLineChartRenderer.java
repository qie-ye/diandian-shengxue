package com.fkw.reportengine.atb.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 扩展轨渲染器 — SVG 折线图（Phase 2-A 志愿分析图表族，配额 2/5）。
 *
 * <p>v1.1 多序列升级（E1 卡6/7 需求）：支持两种 data 契约，坐标 Java 端预计算
 * （openhtmltopdf 不支持 JS/复杂 SVG，对齐 SvgChartAssembler 语义）：
 * <ul>
 *   <li><b>单序列（v1.0 兼容）</b>：{@code [{"label":"应届起薪","value":96000},...]}</li>
 *   <li><b>多序列（v1.1）</b>：{@code [{"name":"计算机","points":[{"label":"应届","value":96000},...]},...]}
 *       —— 每序列一条折线，PALETTE 循环配色，可配图例（props.showLegend=true）。</li>
 * </ul>
 * <p>配色沿用 SvgChartAssembler PALETTE。
 */
@Slf4j
@Component("svg_line_chart")
public class SvgLineChartRenderer implements ComponentRenderer {

    /** 图表配色（对齐 SvgChartAssembler.PALETTE） */
    private static final String[] PALETTE = {"#2563eb", "#0ea5e9", "#22c55e", "#f59e0b", "#ef4444"};

    private static final int W = 700;
    private static final int H = 200;
    private static final int PAD_L = 60;
    private static final int PAD_R = 20;
    private static final int PAD_T = 24;
    private static final int PAD_B = 40;

    @Override
    public String rendererKey() {
        return "svg_line_chart";
    }

    @Override
    public String render(ComponentInstance node, Object data, RenderContext ctx, String componentTemplate) {
        String title = node == null || node.getProps() == null ? ""
                : node.getProps().path("title").asText("");
        boolean showLegend = node != null && node.getProps() != null
                && node.getProps().path("showLegend").asBoolean(false);
        String chartType = node != null && node.getProps() != null
                ? node.getProps().path("chartType").asText("") : "";
        List<Series> seriesList = extractSeries(data, chartType);

        StringBuilder svg = new StringBuilder();
        svg.append("<div class=\"atb-chart atb-card\">");
        if (!title.isBlank()) {
            svg.append("<h3 class=\"atb-chart__title\">").append(esc(title)).append("</h3>");
        }

        // 图例（多序列且 showLegend，或任意多序列自动展示第一序列名）
        if (showLegend && seriesList.size() > 1) {
            svg.append("<div class=\"atb-chart__legend\">");
            for (int i = 0; i < seriesList.size(); i++) {
                svg.append("<span class=\"atb-chart__legend-item\">")
                        .append("<span class=\"atb-chart__legend-dot\" style=\"background:")
                        .append(PALETTE[i % PALETTE.length]).append("\"></span>")
                        .append(esc(seriesList.get(i).name)).append("</span>");
            }
            svg.append("</div>");
        }

        svg.append("<svg class=\"atb-chart__svg\" viewBox=\"0 0 ").append(W).append(" ").append(H)
                .append("\" width=\"100%\" role=\"img\">");

        // 提取所有点（单/多序列统一）→ 判空
        List<Map<String, Object>> flatPoints = flattenPoints(seriesList);
        if (flatPoints.size() < 2) {
            svg.append("<text x=\"").append(W / 2).append("\" y=\"").append(H / 2)
                    .append("\" text-anchor=\"middle\" fill=\"#94a3b8\" font-size=\"14\">暂无数据</text>");
        } else if (seriesList.size() == 1 && seriesList.get(0).name == null) {
            // 单序列旧契约 → 单线绘制
            appendSingleLine(svg, seriesList.get(0));
        } else {
            // 多序列 → 共轴多线
            appendMultiLines(svg, seriesList);
        }
        svg.append("</svg></div>");
        return svg.toString();
    }

    /** 数据 → 序列列表（单/多序列统一解析；空/类型不符 → 空列表走空态）。
     *  v1.2：props.chartType=salary|employment 时识别「推荐专业数据形态」
     *  （zy_employment.employmentFallback，{majorName, avgSalary/avgThreeSalary/avgFiveSalary 或 employmentRate}），
     *  由渲染器预计算坐标（对齐 SvgChartAssembler.salaryChart/employmentChart 语义）。 */
    @SuppressWarnings("unchecked")
    private List<Series> extractSeries(Object data, String chartType) {
        if ("salary".equals(chartType) || "employment".equals(chartType)) {
            List<Series> major = extractMajorSeries(data, chartType);
            if (!major.isEmpty()) {
                return major;
            }
            // 专业形态未命中则回落到标准契约（points/label-value）
        }
        return extractStandardSeries(data);
    }

    /** 标准契约：单序列 [{label,value}] 或多序列 [{name,points:[{label,value}]}] */
    @SuppressWarnings("unchecked")
    private List<Series> extractStandardSeries(Object data) {
        List<Series> series = new ArrayList<>();
        if (!(data instanceof List<?> list)) {
            return series;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> m)) {
                continue;
            }
            Object pointsObj = m.get("points");
            if (pointsObj instanceof List<?> pts) {
                // 多序列契约：[{name, points:[{label,value}]}]
                List<Map<String, Object>> points = new ArrayList<>();
                for (Object p : pts) {
                    if (p instanceof Map<?, ?> pm) {
                        Map<String, Object> point = toPoint(pm);
                        if (point != null) {
                            points.add(point);
                        }
                    }
                }
                Series s = new Series();
                s.name = m.get("name") == null ? null : String.valueOf(m.get("name"));
                s.points = points;
                series.add(s);
            } else {
                // 单序列契约：[{label,value}] → 收集为单个无名序列（全部点进一个 Series）
                Map<String, Object> point = toPoint(m);
                if (point != null) {
                    if (series.isEmpty()) {
                        Series s = new Series();
                        s.name = null;
                        s.points = new ArrayList<>();
                        series.add(s);
                    }
                    series.get(0).points.add(point);
                }
            }
        }
        return series;
    }

    /** 推荐专业数据形态（employmentFallback）：按 chartType 解析为多序列。
     *  salary：每专业 avgSalary/avgThreeSalary/avgFiveSalary → 应届起薪/毕业三年/毕业五年。
     *  employment：每专业 empRateTrend[{year,rate}] 或 employmentRate（% 串）→ 年度就业率。 */
    @SuppressWarnings("unchecked")
    private List<Series> extractMajorSeries(Object data, String chartType) {
        List<Series> series = new ArrayList<>();
        if (!(data instanceof List<?> list)) {
            return series;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> m)) {
                continue;
            }
            Object name = m.get("majorName");
            String majorName = name == null ? "" : String.valueOf(name);
            if ("salary".equals(chartType)) {
                List<Map<String, Object>> points = new ArrayList<>();
                addPointIfNumber(points, "应届起薪", m.get("avgSalary"));
                addPointIfNumber(points, "毕业三年", m.get("avgThreeSalary"));
                addPointIfNumber(points, "毕业五年", m.get("avgFiveSalary"));
                if (!points.isEmpty()) {
                    Series s = new Series();
                    s.name = majorName;
                    s.points = points;
                    series.add(s);
                }
            } else { // employment
                List<Map<String, Object>> points = new ArrayList<>();
                Object trend = m.get("empRateTrend");
                if (trend instanceof List<?> tl && !tl.isEmpty()) {
                    // 优先：逐年级 empRateTrend:[{year,rate}]
                    for (Object t : tl) {
                        if (t instanceof Map<?, ?> tm) {
                            Number rate = toNumber(tm.get("rate"));
                            Object year = tm.get("year");
                            if (rate != null && year != null) {
                                points.add(Map.of(
                                        "label", String.valueOf(year) + "年",
                                        "value", rate.doubleValue()));
                            }
                        }
                    }
                } else {
                    // 降级：employmentRate（"92%" 或数字）合成三年趋势（对齐 SvgChartAssembler 降级逻辑）
                    Double current = parsePercent(m.get("employmentRate"));
                    if (current != null) {
                        points.add(Map.of("label", "2023年", "value", Math.max(0, current - 2)));
                        points.add(Map.of("label", "2024年", "value", Math.max(0, current - 1)));
                        points.add(Map.of("label", "2025年", "value", current));
                    }
                }
                if (!points.isEmpty()) {
                    Series s = new Series();
                    s.name = majorName;
                    s.points = points;
                    series.add(s);
                }
            }
        }
        return series;
    }

    /** 追加数字点（value 必须是 Number 且非 null） */
    private void addPointIfNumber(List<Map<String, Object>> points, String label, Object value) {
        Number n = toNumber(value);
        if (n != null) {
            points.add(Map.of("label", label, "value", n.doubleValue()));
        }
    }

    /** 转 Number：Integer/Long/Double/Number 直取；null/其他 → null */
    private Number toNumber(Object v) {
        return v instanceof Number n ? n : null;
    }

    /** 解析百分比串（"92%" / 92 / 92.5）→ 百分比数值；失败 → null */
    private Double parsePercent(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        String s = String.valueOf(v).trim().replace("%", "").trim();
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** map → {label,value} 点（value 必须 Number，否则 null） */
    private Map<String, Object> toPoint(Map<?, ?> m) {
        Object label = m.get("label");
        Object value = m.get("value");
        if (label == null || !(value instanceof Number n)) {
            return null;
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("label", String.valueOf(label));
        p.put("value", n.doubleValue());
        return p;
    }

    /** 展平所有序列的点（判空用） */
    private List<Map<String, Object>> flattenPoints(List<Series> series) {
        List<Map<String, Object>> all = new ArrayList<>();
        for (Series s : series) {
            all.addAll(s.points);
        }
        return all;
    }

    /** 单序列：y 刻度 + 折线 + 数据点 + x 标签（v1.0 逻辑保留） */
    private void appendSingleLine(StringBuilder svg, Series series) {
        List<Map<String, Object>> pts = series.points;
        double max = pts.stream().mapToDouble(p -> (Double) p.get("value")).max().orElse(0);
        double min = pts.stream().mapToDouble(p -> (Double) p.get("value")).min().orElse(0);
        double lo = Math.min(0, min);
        double hi = max <= lo ? lo + 1 : max;

        int plotW = W - PAD_L - PAD_R;
        int plotH = H - PAD_T - PAD_B;
        int n = pts.size();

        appendYTicks(svg, lo, hi, plotH);
        StringBuilder path = new StringBuilder("M");
        for (int i = 0; i < n; i++) {
            double v = (Double) pts.get(i).get("value");
            int x = PAD_L + (int) Math.round(plotW * i / (double) (n - 1));
            int y = PAD_T + plotH - (int) Math.round((v - lo) / (hi - lo) * plotH);
            if (i == 0) {
                path.append(x).append(",").append(y);
            } else {
                path.append(" L").append(x).append(",").append(y);
            }
            appendPoint(svg, x, y, PALETTE[0], (Double) pts.get(i).get("value"));
            appendXLabel(svg, x, esc((String) pts.get(i).get("label")));
        }
        svg.append("<path d=\"").append(path).append("\" fill=\"none\" stroke=\"").append(PALETTE[0])
                .append("\" stroke-width=\"2.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>");
    }

    /** 多序列：共轴多线（各序列独立折线 + 数据点，x 标签取最长序列） */
    private void appendMultiLines(StringBuilder svg, List<Series> seriesList) {
        // 全局 y 域（跨全部序列的点）
        double max = Double.MIN_VALUE, min = Double.MAX_VALUE;
        for (Series s : seriesList) {
            for (Map<String, Object> p : s.points) {
                double v = (Double) p.get("value");
                max = Math.max(max, v);
                min = Math.min(min, v);
            }
        }
        if (max == Double.MIN_VALUE) { max = 1; }
        if (min == Double.MAX_VALUE) { min = 0; }
        double lo = Math.min(0, min);
        double hi = max <= lo ? lo + 1 : max;

        int plotW = W - PAD_L - PAD_R;
        int plotH = H - PAD_T - PAD_B;

        appendYTicks(svg, lo, hi, plotH);

        // 每序列一条线 + 点 + 序列名下 x 标签（复用最长序列的 label）
        for (int si = 0; si < seriesList.size(); si++) {
            Series s = seriesList.get(si);
            String color = PALETTE[si % PALETTE.length];
            List<Map<String, Object>> pts = s.points;
            if (pts.size() < 2) {
                continue;
            }
            StringBuilder path = new StringBuilder("M");
            for (int i = 0; i < pts.size(); i++) {
                double v = (Double) pts.get(i).get("value");
                int x = PAD_L + (int) Math.round(plotW * i / (double) (pts.size() - 1));
                int y = PAD_T + plotH - (int) Math.round((v - lo) / (hi - lo) * plotH);
                if (i == 0) {
                    path.append(x).append(",").append(y);
                } else {
                    path.append(" L").append(x).append(",").append(y);
                }
                appendPoint(svg, x, y, color, v);
            }
            svg.append("<path d=\"").append(path).append("\" fill=\"none\" stroke=\"").append(color)
                    .append("\" stroke-width=\"2.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>");
        }

        // x 轴标签：取最长序列的 label 对齐
        Series longest = null;
        for (Series s : seriesList) {
            if (longest == null || s.points.size() > longest.points.size()) {
                longest = s;
            }
        }
        if (longest != null && longest.points.size() > 1) {
            List<Map<String, Object>> pts = longest.points;
            for (int i = 0; i < pts.size(); i++) {
                int x = PAD_L + (int) Math.round(plotW * i / (double) (pts.size() - 1));
                appendXLabel(svg, x, esc((String) pts.get(i).get("label")));
            }
        }
    }

    /** y 轴刻度（4 档） */
    private void appendYTicks(StringBuilder svg, double lo, double hi, int plotH) {
        for (int i = 0; i <= 3; i++) {
            double v = lo + (hi - lo) * i / 3.0;
            int y = PAD_T + plotH - (int) Math.round(plotH * i / 3.0);
            svg.append("<line x1=\"").append(PAD_L).append("\" y1=\"").append(y)
                    .append("\" x2=\"").append(W - PAD_R).append("\" y2=\"").append(y)
                    .append("\" stroke=\"#e2e8f0\" stroke-width=\"1\"/>")
                    .append("<text x=\"").append(PAD_L - 8).append("\" y=\"").append(y + 4)
                    .append("\" text-anchor=\"end\" fill=\"#64748b\" font-size=\"12\">")
                    .append(fmt(v)).append("</text>");
        }
    }

    /** 单点：数据点 + 点顶数值 */
    private void appendPoint(StringBuilder svg, int x, int y, String color, double v) {
        svg.append("<circle cx=\"").append(x).append("\" cy=\"").append(y)
                .append("\" r=\"4\" fill=\"").append(color).append("\"/>")
                .append("<text x=\"").append(x).append("\" y=\"").append(y - 8)
                .append("\" text-anchor=\"middle\" fill=\"#334155\" font-size=\"12\">")
                .append(fmt(v)).append("</text>");
    }

    /** x 轴标签 */
    private void appendXLabel(StringBuilder svg, int x, String label) {
        svg.append("<text x=\"").append(x).append("\" y=\"").append(H - PAD_B + 20)
                .append("\" text-anchor=\"middle\" fill=\"#64748b\" font-size=\"12\">")
                .append(label).append("</text>");
    }

    /** 数值展示：>=10000 转 k */
    private String fmt(double v) {
        if (Math.abs(v) >= 10000) {
            double k = v / 10000;
            return (k == Math.floor(k)) ? String.format("%.0fk", k) : String.format("%.1fk", k);
        }
        return (v == Math.floor(v)) ? String.format("%.0f", v) : String.format("%.1f", v);
    }

    private String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** 内部序列模型 */
    private static final class Series {
        String name;
        List<Map<String, Object>> points = new ArrayList<>();
    }
}
