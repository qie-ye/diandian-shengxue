package com.fkw.reportengine.atb.render;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 扩展轨渲染器 — SVG 柱状图（V1 唯一扩展轨成员，配额 1/5）。
 *
 * <p>消费 dataSchema：{@code [{"label":"应届","value":96000},...]}；
 * 复用 {@link com.fkw.reportengine.render.SvgChartAssembler} 的图模型语义（yTicks/xLabels/坐标预计算，
 * openhtmltopdf 不支持 JS/复杂 SVG —— 坐标必须 Java 端算好）。
 * <p>配色沿用 SvgChartAssembler PALETTE 首色（#2563eb 品牌蓝）。
 */
@Slf4j
@Component("svg_chart")
public class SvgChartRenderer implements ComponentRenderer {

    /** 图表配色（对齐 SvgChartAssembler.PALETTE） */
    private static final String[] PALETTE = {"#2563eb", "#0ea5e9", "#22c55e", "#f59e0b", "#ef4444"};

    /** viewBox 尺寸（对齐 SvgChartAssembler baseChart 语义：宽 700） */
    private static final int W = 700;
    private static final int H = 200;
    private static final int PAD_L = 60;
    private static final int PAD_R = 20;
    private static final int PAD_T = 24;
    private static final int PAD_B = 40;

    @Override
    public String rendererKey() {
        return "svg_chart";
    }

    @Override
    public String render(ComponentInstance node, Object data, RenderContext ctx, String componentTemplate) {
        List<Map<String, Object>> bars = extractBars(data);
        String title = node.getProps() == null ? "" : node.getProps().path("title").asText("");

        StringBuilder svg = new StringBuilder();
        svg.append("<div class=\"atb-chart atb-card\">");
        if (!title.isBlank()) {
            svg.append("<h3 class=\"atb-chart__title\">").append(esc(title)).append("</h3>");
        }
        svg.append("<svg class=\"atb-chart__svg\" viewBox=\"0 0 ").append(W).append(" ").append(H)
                .append("\" width=\"100%\" role=\"img\">");

        if (bars.isEmpty()) {
            // 无数据：空态图框（占位不白屏）
            svg.append("<rect x=\"0\" y=\"0\" width=\"").append(W).append("\" height=\"").append(H)
                    .append("\" fill=\"none\"/>")
                    .append("<text x=\"").append(W / 2).append("\" y=\"").append(H / 2)
                    .append("\" text-anchor=\"middle\" fill=\"#94a3b8\" font-size=\"14\">暂无数据</text>");
        } else {
            appendChart(svg, bars);
        }
        svg.append("</svg></div>");
        return svg.toString();
    }

    /** data → [{label,value}] 列表（类型不符/空 → 空列表走空态） */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractBars(Object data) {
        List<Map<String, Object>> bars = new ArrayList<>();
        if (!(data instanceof List<?> list)) {
            return bars;
        }
        for (Object item : list) {
            if (item instanceof Map<?, ?> m) {
                Object label = m.get("label");
                Object value = m.get("value");
                Double v = value instanceof Number n ? n.doubleValue() : null;
                if (label != null && v != null) {
                    Map<String, Object> bar = new LinkedHashMap<>();
                    bar.put("label", String.valueOf(label));
                    bar.put("value", v);
                    bars.add(bar);
                }
            }
        }
        return bars;
    }

    /** 柱状图主体：y 轴刻度 + 柱 + x 轴标签（坐标全 Java 预计算） */
    private void appendChart(StringBuilder svg, List<Map<String, Object>> bars) {
        double max = bars.stream().mapToDouble(b -> (Double) b.get("value")).max().orElse(0);
        double min = bars.stream().mapToDouble(b -> (Double) b.get("value")).min().orElse(0);
        double lo = Math.min(0, min);
        double hi = max <= lo ? lo + 1 : max;

        int plotW = W - PAD_L - PAD_R;
        int plotH = H - PAD_T - PAD_B;
        int n = bars.size();
        double slot = plotW / (double) n;
        double barW = Math.min(slot * 0.6, 90);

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

        // 柱 + x 标签
        for (int i = 0; i < n; i++) {
            Map<String, Object> b = bars.get(i);
            double v = (Double) b.get("value");
            int barH = (int) Math.round((v - lo) / (hi - lo) * plotH);
            int x = PAD_L + (int) Math.round(i * slot + (slot - barW) / 2);
            int y = PAD_T + plotH - barH;
            String color = PALETTE[i % PALETTE.length];
            svg.append("<rect x=\"").append(x).append("\" y=\"").append(y)
                    .append("\" width=\"").append((int) barW).append("\" height=\"").append(Math.max(barH, 1))
                    .append("\" rx=\"4\" fill=\"").append(color).append("\"/>")
                    // 柱顶数值
                    .append("<text x=\"").append(x + (int) (barW / 2)).append("\" y=\"").append(y - 6)
                    .append("\" text-anchor=\"middle\" fill=\"#334155\" font-size=\"12\">")
                    .append(fmt(v)).append("</text>")
                    // x 轴标签
                    .append("<text x=\"").append(PAD_L + (int) Math.round(i * slot + slot / 2)).append("\" y=\"")
                    .append(H - PAD_B + 20).append("\" text-anchor=\"middle\" fill=\"#64748b\" font-size=\"12\">")
                    .append(esc((String) b.get("label"))).append("</text>");
        }
    }

    /** 数值展示：>=10000 转 k（如 96k），否则原值（最多 1 位小数） */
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
