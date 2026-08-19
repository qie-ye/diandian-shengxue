package com.fkw.reportengine.render;

import org.knowm.xchart.*;
import org.knowm.xchart.style.Styler;
import org.knowm.xchart.style.markers.SeriesMarkers;
import lombok.extern.slf4j.Slf4j;

import java.awt.*;
import java.util.*;
import java.util.List;

/**
 * 报告图表渲染器 — XChart 生成 PNG 位图
 *
 * 无头渲染，服务端直接输出 base64 PNG 字符串，
 * 注入 dataContext 供 FreeMarker 模板以 <img src="data:image/png;base64,..."> 渲染。
 */
@Slf4j
public class ChartRenderer {

    private static final Color BLUE  = new Color(76, 109, 233);
    private static final Color ORANGE = new Color(242, 153, 74);
    private static final Color GREEN = new Color(31, 183, 128);
    private static final Color[] COLORS = {BLUE, ORANGE, GREEN};
    private static final int CHART_W = 560;
    private static final int CHART_H = 300;

    /**
     * 薪酬趋势折线图 — 3 个专业 × 3 个时间点 (data-asset recommend_majors 格式)
     */
    public static String renderSalaryTrend(List<Map<String, Object>> majors) {
        try {
            if (majors == null || majors.isEmpty()) return null;

            XYChart chart = new XYChartBuilder()
                .width(CHART_W).height(CHART_H)
                .title("薪酬趋势")
                .xAxisTitle("工作时间").yAxisTitle("月薪(元)")
                .build();

            chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
            chart.getStyler().setMarkerSize(6);
            chart.getStyler().setChartBackgroundColor(Color.WHITE);
            chart.getStyler().setPlotGridLinesVisible(true);

            double[] x = {0, 1, 2};
            chart.getStyler().setxAxisTickLabelsFormattingFunction(v -> {
                if (v == 0.0) return "应届起薪";
                if (v == 1.0) return "3年后";
                if (v == 2.0) return "5年后";
                return String.valueOf(v);
            });

            for (int i = 0; i < majors.size() && i < COLORS.length; i++) {
                Map<String, Object> m = majors.get(i);
                double v1 = extractNum(m.get("avgSalary")) / 12.0;
                double v2 = extractNum(m.get("avgThreeSalary")) / 12.0;
                double v3 = extractNum(m.get("avgFiveSalary")) / 12.0;
                // 专业存在即进入图表（与 SvgChartAssembler 一致：薪资缺失/全 0 不丢线，只影响点值）
                XYSeries series = chart.addSeries(
                    String.valueOf(m.getOrDefault("majorName", "专业" + (i+1))),
                    x, new double[]{v1, v2, v3});
                series.setLineColor(COLORS[i]);
                series.setMarkerColor(COLORS[i]);
                series.setMarker(SeriesMarkers.CIRCLE);
            }

            return encodePng(chart);
        } catch (Exception e) {
            log.warn("[ChartRenderer] 薪酬趋势图生成失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 就业趋势折线图 — 3 个专业 × 3 年就业率 (data-asset recommend_majors 格式)
     */
    public static String renderEmploymentTrend(List<Map<String, Object>> majors) {
        try {
            if (majors == null || majors.isEmpty()) return null;

            XYChart chart = new XYChartBuilder()
                .width(CHART_W).height(CHART_H)
                .title("就业趋势")
                .xAxisTitle("年份").yAxisTitle("就业率(%)")
                .build();

            chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
            chart.getStyler().setMarkerSize(6);
            chart.getStyler().setChartBackgroundColor(Color.WHITE);
            chart.getStyler().setPlotGridLinesVisible(true);

            double[] years = {2023, 2024, 2025};

            for (int i = 0; i < majors.size() && i < COLORS.length; i++) {
                Map<String, Object> m = majors.get(i);
                double currentRate = parseEmploymentRate(m.get("employmentRate"));
                // 就业率为空也保留专业（与 SvgChartAssembler 一致：不丢线，落底部占位）
                double[] rates = currentRate > 0
                        ? new double[]{currentRate - 2, currentRate - 1, currentRate}
                        : new double[]{0, 0, 0};
                XYSeries series = chart.addSeries(
                    String.valueOf(m.getOrDefault("majorName", "专业" + (i+1))),
                    years, rates);
                series.setLineColor(COLORS[i]);
                series.setMarkerColor(COLORS[i]);
                series.setMarker(SeriesMarkers.CIRCLE);
            }

            return encodePng(chart);
        } catch (Exception e) {
            log.warn("[ChartRenderer] 就业趋势图生成失败: {}", e.getMessage());
            return null;
        }
    }

    private static double parseEmploymentRate(Object v) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) {
            String[] parts = s.split("-|~|%");
            double sum = 0;
            int count = 0;
            for (String p : parts) {
                String t = p.trim();
                if (t.isEmpty()) continue;
                try { sum += Double.parseDouble(t); count++; } catch (NumberFormatException e) { log.debug("无法解析数值: {}", p); }
            }
            return count > 0 ? sum / count : 0;
        }
        return 0;
    }

    /**
     * 录取趋势折线图 — 3 所学校 × 3 年
     */
    public static String renderAdmissionTrend(List<Map<String, Object>> admissionTrendList) {
        try {
            if (admissionTrendList == null || admissionTrendList.isEmpty()) return null;

            XYChart chart = new XYChartBuilder()
                .width(CHART_W).height(CHART_H)
                .title("录取趋势解读")
                .xAxisTitle("年份").yAxisTitle("录取位次(名)")
                .build();

            chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
            chart.getStyler().setMarkerSize(6);
            chart.getStyler().setChartBackgroundColor(Color.WHITE);
            chart.getStyler().setPlotGridLinesVisible(true);

            double[] years = {2022, 2023, 2024};

            for (int i = 0; i < admissionTrendList.size() && i < COLORS.length; i++) {
                Map<String, Object> ata = admissionTrendList.get(i);
                Object trends = ata.get("rankTrends");
                if (!(trends instanceof List)) continue;

                @SuppressWarnings("unchecked")
                List<Map<String, Object>> rankTrends = (List<Map<String, Object>>) trends;
                double[] yData = new double[3];
                for (int j = 0; j < Math.min(3, rankTrends.size()); j++) {
                    yData[j] = extractNum(rankTrends.get(j).get("rank"));
                }

                XYSeries series = chart.addSeries(
                    String.valueOf(ata.getOrDefault("universityName", "院校" + (i+1))),
                    years, yData);
                series.setLineColor(COLORS[i]);
                series.setMarkerColor(COLORS[i]);
                series.setMarker(SeriesMarkers.CIRCLE);
            }

            return encodePng(chart);
        } catch (Exception e) {
            log.warn("[ChartRenderer] 录取趋势图生成失败: {}", e.getMessage());
            return null;
        }
    }

    private static String encodePng(Object chartObj) throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        BitmapEncoder.saveBitmap((org.knowm.xchart.internal.chartpart.Chart<?, ?>) chartObj,
            baos, BitmapEncoder.BitmapFormat.PNG);
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    private static double extractNum(Object obj) {
        if (obj == null) return 0;
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        String s = String.valueOf(obj).replaceAll("[^0-9.\\-]", "");
        if (s.isEmpty()) return 0;
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
    }
}
