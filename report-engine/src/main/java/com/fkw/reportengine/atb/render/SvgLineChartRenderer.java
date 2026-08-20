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
 * <p>消费 dataSchema：{@code [{"label":"应届起薪","value":96000},...]} 单序列折线，
 * 坐标 Java 端预计算（openhtmltopdf 不支持 JS/复杂 SVG，对齐 SvgChartAssembler 语义）。
 * <p>配色沿用 SvgChartAssembler PALETTE 首色。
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
        List<Map<String, Object>> points = extractPoints(data);
        String title = node == null || node.getProps() == null ? ""
                : node.getProps().path("title").asText("");

        StringBuilder svg = new StringBuilder();
        svg.append("<div class=\"atb-chart atb-card\">");
        if (!title.isBlank()) {
            svg.append("<h3 class=\"atb-chart__title\">").append(esc(title)).append("</h3>");
        }
        svg.append("<svg class=\"atb-chart__svg\" viewBox=\"0 0 ").append(W).append(" ").append(H)
                .append("\" width=\"100%\" role=\"img\">");

        if (points.size() < 2) {
            svg.append("<text x=\"").append(W / 2).append("\" y=\"").append(H / 2)
                    .append("\" text-anchor=\"middle\" fill=\"#94a3b8\" font-size=\"14\">暂无数据</text>");
        } else {
            appendLine(svg, points);
        }
        svg.append("</svg></div>");
        return svg.toString();
    }

    /** data → [{label,value}] 列表（<2 点走空态） */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractPoints(Object data) {
        List<Map<String, Object>> pts = new ArrayList<>();
        if (!(data instanceof List<?> list)) {
            return pts;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> m) {
                Object label = m.get("label");
                Object value = m.get("value");
                Double v = value instanceof Number n ? n.doubleValue() : null;
                if (label != null && v != null) {
                    Map<String, Object> p = new LinkedHashMap<>();
                    p.put("label", String.valueOf(label));
                    p.put("value", v);
                    pts.add(p);
                }
            }
        }
        return pts;
    }

    /** 折线主体：y 刻度 + 折线 + 数据点 + x 标签（坐标全 Java 预计算） */
    private void appendLine(StringBuilder svg, List<Map<String, Object>> pts) {
        double max = pts.stream().mapToDouble(p -> (Double) p.get("value")).max().orElse(0);
        double min = pts.stream().mapToDouble(p -> (Double) p.get("value")).min().orElse(0);
        double lo = Math.min(0, min);
        double hi = max <= lo ? lo + 1 : max;

        int plotW = W - PAD_L - PAD_R;
        int plotH = H - PAD_T - PAD_B;
        int n = pts.size();

        // y 轴刻度（4 档）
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

        // 折线路径 + 点 + x 标签
        StringBuilder path = new StringBuilder("M");
        int prevX = 0, prevY = 0;
        for (int i = 0; i < n; i++) {
            double v = (Double) pts.get(i).get("value");
            int x = PAD_L + (int) Math.round(plotW * i / (double) (n - 1));
            int y = PAD_T + plotH - (int) Math.round((v - lo) / (hi - lo) * plotH);
            if (i == 0) {
                path.append(x).append(",").append(y);
            } else {
                path.append(" L").append(x).append(",").append(y);
            }
            prevX = x;
            prevY = y;
            // 数据点
            svg.append("<circle cx=\"").append(x).append("\" cy=\"").append(y)
                    .append("\" r=\"4\" fill=\"").append(PALETTE[0]).append("\"/>")
                    .append("<text x=\"").append(x).append("\" y=\"").append(y - 8)
                    .append("\" text-anchor=\"middle\" fill=\"#334155\" font-size=\"12\">")
                    .append(fmt(v)).append("</text>")
                    // x 轴标签
                    .append("<text x=\"").append(x).append("\" y=\"").append(H - PAD_B + 20)
                    .append("\" text-anchor=\"middle\" fill=\"#64748b\" font-size=\"12\">")
                    .append(esc((String) pts.get(i).get("label"))).append("</text>");
        }
        svg.append("<path d=\"").append(path).append("\" fill=\"none\" stroke=\"").append(PALETTE[0])
                .append("\" stroke-width=\"2.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>");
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
}
