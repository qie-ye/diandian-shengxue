package com.fkw.reportengine;

import org.knowm.xchart.*;
import org.knowm.xchart.style.Styler;
import org.knowm.xchart.style.markers.SeriesMarkers;
import org.knowm.xchart.style.lines.SeriesLines;
import org.knowm.xchart.BitmapEncoder;

import java.awt.*;
import java.io.File;
import java.util.*;

/**
 * XChart 图表效果演示 — 用 mock 数据生成 3 张图
 */
public class ChartDemoRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("===== XChart 效果演示 =====");
        demoSalaryTrend();
        demoEmploymentTrend();
        demoAdmissionTrend();
        System.out.println("===== 3 张图已生成到当前目录 =====");
    }

    static void demoSalaryTrend() throws Exception {
        XYChart chart = new XYChartBuilder()
            .width(560).height(300)
            .title("薪酬趋势")
            .xAxisTitle("工作时间")
            .yAxisTitle("月薪(元)")
            .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
        chart.getStyler().setDefaultSeriesRenderStyle(org.knowm.xchart.XYSeries.XYSeriesRenderStyle.Line);
        chart.getStyler().setMarkerSize(6);
        chart.getStyler().setPlotGridLinesVisible(true);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);

        double[] x = {0, 1, 2};
        String[] timeLabels = {"应届起薪", "毕业三年", "毕业五年"};
        chart.getStyler().setxAxisTickLabelsFormattingFunction(v -> {
            if (v == 0.0) return "应届起薪";
            if (v == 1.0) return "毕业三年";
            if (v == 2.0) return "毕业五年";
            return String.valueOf(v);
        });

        XYSeries s1 = chart.addSeries("计算机类", x, new double[]{8000, 12000, 20000});
        s1.setLineColor(new Color(76, 109, 233));
        s1.setMarkerColor(new Color(76, 109, 233));
        s1.setMarker(SeriesMarkers.CIRCLE);

        XYSeries s2 = chart.addSeries("电子信息类", x, new double[]{7000, 10000, 15000});
        s2.setLineColor(new Color(242, 153, 74));
        s2.setMarkerColor(new Color(242, 153, 74));
        s2.setMarker(SeriesMarkers.CIRCLE);

        XYSeries s3 = chart.addSeries("临床医学", x, new double[]{10000, 18000, 25000});
        s3.setLineColor(new Color(31, 183, 128));
        s3.setMarkerColor(new Color(31, 183, 128));
        s3.setMarker(SeriesMarkers.CIRCLE);

        BitmapEncoder.saveBitmap(chart, "chart-salary.png", BitmapEncoder.BitmapFormat.PNG);
        System.out.println("chart-salary.png 已生成");
    }

    static void demoEmploymentTrend() throws Exception {
        CategoryChart chart = new CategoryChartBuilder()
            .width(560).height(300)
            .title("就业趋势")
            .xAxisTitle("行业")
            .yAxisTitle("增长率(%)")
            .build();

        chart.getStyler().setLegendVisible(false);
        chart.getStyler().setDefaultSeriesRenderStyle(org.knowm.xchart.CategorySeries.CategorySeriesRenderStyle.Bar);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);
        chart.getStyler().setPlotGridLinesVisible(true);

        java.util.List<String> industries = Arrays.asList("AI与大模型", "云计算/大数据", "传统IT运维");
        java.util.List<Number> rates = Arrays.asList(45, 30, -5);
        CategorySeries series = chart.addSeries("行业增长率", industries, rates);
        series.setFillColor(new Color(76, 109, 233));

        BitmapEncoder.saveBitmap(chart, "chart-employment.png", BitmapEncoder.BitmapFormat.PNG);
        System.out.println("chart-employment.png 已生成");
    }

    static void demoAdmissionTrend() throws Exception {
        XYChart chart = new XYChartBuilder()
            .width(560).height(300)
            .title("录取趋势解读")
            .xAxisTitle("年份")
            .yAxisTitle("录取位次(名)")
            .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.OutsideE);
        chart.getStyler().setDefaultSeriesRenderStyle(org.knowm.xchart.XYSeries.XYSeriesRenderStyle.Line);
        chart.getStyler().setMarkerSize(6);
        chart.getStyler().setPlotGridLinesVisible(true);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);

        double[] years = {2022, 2023, 2024};

        XYSeries s1 = chart.addSeries("中山大学", years, new double[]{20000, 19000, 18000});
        s1.setLineColor(new Color(76, 109, 233));
        s1.setMarkerColor(new Color(76, 109, 233));
        s1.setMarker(SeriesMarkers.CIRCLE);

        XYSeries s2 = chart.addSeries("华南理工大学", years, new double[]{23000, 22000, 21000});
        s2.setLineColor(new Color(242, 153, 74));
        s2.setMarkerColor(new Color(242, 153, 74));
        s2.setMarker(SeriesMarkers.CIRCLE);

        XYSeries s3 = chart.addSeries("深圳大学", years, new double[]{24000, 23500, 22000});
        s3.setLineColor(new Color(31, 183, 128));
        s3.setMarkerColor(new Color(31, 183, 128));
        s3.setMarker(SeriesMarkers.CIRCLE);

        BitmapEncoder.saveBitmap(chart, "chart-admission.png", BitmapEncoder.BitmapFormat.PNG);
        System.out.println("chart-admission.png 已生成");
    }
}
