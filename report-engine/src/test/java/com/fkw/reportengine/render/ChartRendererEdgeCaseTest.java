package com.fkw.reportengine.render;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ChartRenderer 边界")
class ChartRendererEdgeCaseTest {

    @Test
    @DisplayName("salaryTrendList为null → 返回null")
    void shouldReturnNullWhenSalaryTrendListIsNull() {
        assertNull(ChartRenderer.renderSalaryTrend(null));
    }

    @Test
    @DisplayName("salaryTrendList为空列表 → 返回null")
    void shouldReturnNullWhenSalaryTrendListIsEmpty() {
        assertNull(ChartRenderer.renderSalaryTrend(Collections.emptyList()));
    }

    @Test
    @DisplayName("salaryTrendList有数据 → 返回Base64 PNG")
    void shouldReturnBase64PngWhenSalaryDataExists() {
        List<Map<String, Object>> data = List.of(
                Map.of("majorName", "计算机科学",
                        "entryLevelSalary", "8000元/月",
                        "salaryAfter2Year", "12000元/月",
                        "salaryAfter5Years", "18000元/月")
        );

        String result = ChartRenderer.renderSalaryTrend(data);

        assertNotNull(result);
        assertFalse(result.isEmpty(), "有数据时应生成Base64 PNG");
        assertTrue(result.length() > 100, "Base64应有一定长度");
    }

    @Test
    @DisplayName("employmentByMajor为null → 返回null")
    void shouldReturnNullWhenEmploymentIsNull() {
        assertNull(ChartRenderer.renderEmploymentTrend(null));
    }

    @Test
    @DisplayName("employmentByMajor为空列表 → 返回null")
    void shouldReturnNullWhenEmploymentIsEmpty() {
        assertNull(ChartRenderer.renderEmploymentTrend(Collections.emptyList()));
    }

    @Test
    @DisplayName("employmentByMajor有数据 → 返回Base64 PNG")
    void shouldReturnBase64PngWhenEmploymentDataExists() {
        List<Map<String, Object>> data = List.of(
                Map.of("majorName", "计算机科学",
                        "employmentRate", "95",
                        "demandGrowth", "12")
        );

        String result = ChartRenderer.renderEmploymentTrend(data);

        assertNotNull(result);
        assertFalse(result.isEmpty());
        assertTrue(result.length() > 100);
    }

    @Test
    @DisplayName("admissionTrendList为null → 返回null")
    void shouldReturnNullWhenAdmissionIsNull() {
        assertNull(ChartRenderer.renderAdmissionTrend(null));
    }

    @Test
    @DisplayName("admissionTrendList为空列表 → 返回null")
    void shouldReturnNullWhenAdmissionIsEmpty() {
        assertNull(ChartRenderer.renderAdmissionTrend(Collections.emptyList()));
    }

    @Test
    @DisplayName("admissionTrendList有数据 → 返回Base64 PNG")
    void shouldReturnBase64PngWhenAdmissionDataExists() {
        List<Map<String, Object>> rankTrends1 = List.of(
                Map.of("rank", 10500),
                Map.of("rank", 10200),
                Map.of("rank", 10000)
        );

        List<Map<String, Object>> data = List.of(
                Map.of("universityName", "中山大学", "rankTrends", rankTrends1)
        );

        String result = ChartRenderer.renderAdmissionTrend(data);

        assertNotNull(result);
        assertFalse(result.isEmpty());
        assertTrue(result.length() > 100);
    }

    @Test
    @DisplayName("数字字段含中文单位 → extractNum正确提取")
    void shouldExtractNumberWithChineseUnit() {
        List<Map<String, Object>> data = List.of(
                Map.of("majorName", "测试",
                        "entryLevelSalary", "8,000元/月",
                        "salaryAfter2Year", "12,000.50元/月",
                        "salaryAfter5Years", "18k/月")
        );

        String result = ChartRenderer.renderSalaryTrend(data);

        assertNotNull(result, "含中文单位的数字应正确提取并生成图表");
    }
}
