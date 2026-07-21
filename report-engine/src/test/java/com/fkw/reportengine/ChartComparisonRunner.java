package com.fkw.reportengine;

import org.knowm.xchart.*;
import org.knowm.xchart.style.Styler;
import org.knowm.xchart.style.markers.SeriesMarkers;

import java.awt.*;
import java.util.*;

/**
 * 三年就业数据图表对比 — 3 种方案
 */
public class ChartComparisonRunner {

    private static final Color BLUE = new Color(76, 109, 233);
    private static final Color ORANGE = new Color(242, 153, 74);
    private static final Color GREEN = new Color(31, 183, 128);
    private static final Color LIGHT_BLUE = new Color(107, 138, 240);
    private static final Color LIGHT_ORANGE = new Color(245, 180, 120);
    private static final Color LIGHT_GREEN = new Color(100, 200, 160);
    private static final int W = 560;
    private static final int H = 300;

    public static void main(String[] args) throws Exception {
        System.out.println("===== 三年数据图表方案对比 =====");
        option1_GroupedBar3Year();
        option2_SmallMultiples();
        option3_LineChartDual();
        System.out.println("3 种方案已生成");
    }

    /**
     * 方案1: 分组柱状图(3年×2指标×3专业) — 拥挤但信息全
     */
    static void option1_GroupedBar3Year() throws Exception {
        CategoryChart chart = new CategoryChartBuilder()
            .width(W).height(H)
            .title("就业趋势（3年对比）")
            .xAxisTitle("专业方向").yAxisTitle("百分比(%)")
            .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);
        chart.getStyler().setPlotGridLinesVisible(true);

        java.util.List<String> majors = Arrays.asList("计算机类", "电子信息类", "临床医学");

        chart.addSeries("2022就业率", majors, Arrays.asList(93, 90, 96)).setFillColor(LIGHT_BLUE);
        chart.addSeries("2023就业率", majors, Arrays.asList(94, 91, 97)).setFillColor(BLUE);
        chart.addSeries("2024就业率", majors, Arrays.asList(95, 92, 98)).setFillColor(new Color(30, 60, 180));
        chart.addSeries("2022增长", majors, Arrays.asList(35, 22, 12)).setFillColor(LIGHT_ORANGE);
        chart.addSeries("2023增长", majors, Arrays.asList(40, 26, 14)).setFillColor(ORANGE);
        chart.addSeries("2024增长", majors, Arrays.asList(45, 30, 15)).setFillColor(new Color(200, 100, 20));

        BitmapEncoder.saveBitmap(chart, "chart-opt1-grouped-3year.png", BitmapEncoder.BitmapFormat.PNG);
        System.out.println("chart-opt1-grouped-3year.png");
    }

    /**
     * 方案2: 小倍数图(3专业各一张) — 清晰但占空间大
     */
    static void option2_SmallMultiples() throws Exception {
        String[] majorNames = {"计算机类", "电子信息类", "临床医学"};
        double[][] rates = {{93,94,95}, {90,91,92}, {96,97,98}};
        double[][] growths = {{35,40,45}, {22,26,30}, {12,14,15}};

        for (int i = 0; i < 3; i++) {
            XYChart chart = new XYChartBuilder()
                .width(280).height(220)
                .title(majorNames[i])
                .xAxisTitle("年份").yAxisTitle("百分比(%)")
                .build();

            chart.getStyler().setLegendVisible(false);
            chart.getStyler().setMarkerSize(5);
            chart.getStyler().setChartBackgroundColor(Color.WHITE);
            chart.getStyler().setPlotGridLinesVisible(true);

            double[] years = {2022, 2023, 2024};

            XYSeries s1 = chart.addSeries("就业率", years, rates[i]);
            s1.setLineColor(BLUE);
            s1.setMarkerColor(BLUE);
            s1.setMarker(SeriesMarkers.CIRCLE);

            XYSeries s2 = chart.addSeries("需求增长", years, growths[i]);
            s2.setLineColor(ORANGE);
            s2.setMarkerColor(ORANGE);
            s2.setMarker(SeriesMarkers.DIAMOND);

            BitmapEncoder.saveBitmap(chart, "chart-opt2-" + majorNames[i] + ".png", BitmapEncoder.BitmapFormat.PNG);
        }
        System.out.println("chart-opt2-*.png (3 files)");
    }

    /**
     * 方案3: 双线折线图(2指标×3年, 每专业独立Y轴) — 最适合趋势分析
     */
    static void option3_LineChartDual() throws Exception {
        String[] majorNames = {"计算机类", "电子信息类", "临床医学"};
        double[][] rates = {{93,94,95}, {90,91,92}, {96,97,98}};
        double[][] growths = {{35,40,45}, {22,26,30}, {12,14,15}};

        XYChart chart = new XYChartBuilder()
            .width(W).height(H)
            .title("就业趋势（3年走势）")
            .xAxisTitle("年份").yAxisTitle("百分比(%)")
            .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
        chart.getStyler().setMarkerSize(6);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);
        chart.getStyler().setPlotGridLinesVisible(true);

        double[] years = {2022, 2023, 2024};
        Color[] rateColors = {BLUE, LIGHT_BLUE, GREEN};
        Color[] growthColors = {ORANGE, LIGHT_ORANGE, LIGHT_GREEN};

        for (int i = 0; i < 3; i++) {
            XYSeries s1 = chart.addSeries(majorNames[i] + "-就业率", years, rates[i]);
            s1.setLineColor(rateColors[i]);
            s1.setMarkerColor(rateColors[i]);
            s1.setMarker(SeriesMarkers.CIRCLE);

            XYSeries s2 = chart.addSeries(majorNames[i] + "-增长", years, growths[i]);
            s2.setLineColor(growthColors[i]);
            s2.setMarkerColor(growthColors[i]);
            s2.setMarker(SeriesMarkers.DIAMOND);
        }

        BitmapEncoder.saveBitmap(chart, "chart-opt3-line-dual.png", BitmapEncoder.BitmapFormat.PNG);
        System.out.println("chart-opt3-line-dual.png");
    }
}
