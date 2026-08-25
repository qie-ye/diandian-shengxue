package com.fkw.appservice.controller;

import com.fkw.appservice.client.ReportEngineClient;
import com.fkw.common.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportWxController")
class ReportWxControllerTest {

    @Mock
    private ReportEngineClient reportEngineClient;

    @InjectMocks
    private ReportWxController controller;

    @BeforeEach
    void setUp() {
        // each test sets up its own stubs
    }

    @Test
    @DisplayName("POST /submit 返回 taskId")
    void shouldSubmitAndReturnTaskId() {
        when(reportEngineClient.submitGenerate(any()))
            .thenReturn(Mono.just(ApiResponse.success(Map.of("taskId", "task-123"))));

        ReportWxController.GenerateReq req = new ReportWxController.GenerateReq();
        req.setTemplateCode("zhiyuan_E1");
        req.setStudentId(12345L);
        req.setUserId(1L);
        req.setLevel(2);
        req.setProvince("广东");
        req.setSubjectType("物理");
        req.setBatch("本科批");

        var result = controller.submitGenerate(req).block();
        assertNotNull(result);
        assertEquals(0, result.getCode());
        assertEquals("task-123", result.getData().get("taskId"));
    }

    @Test
    @DisplayName("GET /status/{taskId} 返回状态+htmlPreview+pdfUrl")
    void shouldQueryStatus() {
        when(reportEngineClient.queryStatus("task-123"))
            .thenReturn(Mono.just(ApiResponse.success(Map.of(
                "taskId", "task-123", "status", "SUCCESS", "progressPercent", 100,
                "htmlPreview", "<html>...</html>", "pdfUrl", "https://cdn/demo.pdf"))));

        var result = controller.queryStatus("task-123").block();
        assertEquals("SUCCESS", result.getData().get("status"));
        assertEquals("<html>...</html>", result.getData().get("htmlPreview"));
        assertEquals("https://cdn/demo.pdf", result.getData().get("pdfUrl"));
    }

    @Test
    @DisplayName("GET /progress/{taskId} 返回进度百分比")
    void shouldQueryProgress() {
        when(reportEngineClient.queryProgress("task-123"))
            .thenReturn(Mono.just(ApiResponse.success(Map.of(
                "taskId", "task-123", "status", "GENERATING", "percent", 50))));

        var result = controller.queryProgress("task-123").block();
        assertEquals(50, result.getData().get("percent"));
    }

    @Test
    @DisplayName("GET /download/{fileId} 返回下载URL")
    void shouldGetPdfUrl() {
        when(reportEngineClient.getPdfUrl("file-456"))
            .thenReturn(Mono.just(ApiResponse.success("https://cdn/report.pdf")));

        var result = controller.getPdfUrl("file-456").block();
        assertEquals("https://cdn/report.pdf", result.getData());
    }

    @Test
    @DisplayName("POST /rate 提交评分成功")
    void shouldSubmitRating() {
        when(reportEngineClient.submitRating("task-123", 4))
            .thenReturn(Mono.just(ApiResponse.success()));

        ReportWxController.RateReq req = new ReportWxController.RateReq();
        req.setTaskId("task-123");
        req.setRating(4);

        var result = controller.submitRating(req).block();
        assertEquals(0, result.getCode());
    }

    @Test
    @DisplayName("GET /price/{typeCode} 返回定价")
    void shouldGetPricing() {
        when(reportEngineClient.getPricing("STANDARD"))
            .thenReturn(Mono.just(ApiResponse.success(Map.of(
                "typeCode", "STANDARD", "energyCost", 50,
                "features", List.of("数据表格", "AI数据分析")))));

        var result = controller.getPricing("STANDARD").block();
        assertNotNull(result.getData());
        assertEquals(50, result.getData().get("energyCost"));
    }

    @Test
    @DisplayName("GET /history 返回历史列表")
    void shouldListReports() {
        when(reportEngineClient.listReports(anyLong(), isNull()))
            .thenReturn(Mono.just(ApiResponse.success(List.of())));
        var result = controller.listReports(12345L, null).block();
        assertEquals(0, result.getCode());
    }

    @Test
    @DisplayName("GET /{taskId}/aspirations 返回该报告志愿表快照")
    void shouldGetAspirations() {
        Map<String, Object> snapshot = Map.of(
            "aspirations", List.of(Map.of("school", "清华大学", "major", "计算机")),
            "majorHistory", Map.of("majors", List.of()),
            "recommendMajors", Map.of()
        );
        when(reportEngineClient.getAspirations("task-123"))
            .thenReturn(Mono.just(ApiResponse.success(snapshot)));

        var result = controller.getAspirations("task-123").block();

        assertNotNull(result);
        assertEquals(0, result.getCode());
        assertNotNull(result.getData().get("aspirations"));
        verify(reportEngineClient).getAspirations("task-123");
    }

    @Test
    @DisplayName("POST /submit-batch 返回批量结果")
    void shouldBatchSubmit() {
        List<Map<String, Object>> batchResult = new java.util.ArrayList<>();
        Map<String, Object> item = new java.util.HashMap<>();
        item.put("studentId", 1);
        item.put("taskId", "task-1");
        item.put("error", null);
        batchResult.add(item);

        when(reportEngineClient.generateBatch(any()))
            .thenReturn(Mono.just(ApiResponse.success(batchResult)));

        ReportWxController.BatchGenerateReq req = new ReportWxController.BatchGenerateReq();
        req.setTemplateCode("zhiyuan_E1");
        req.setStudentIds(List.of(1L, 2L));
        req.setUserId(1L);
        req.setLevel(1);

        var result = controller.generateBatch(req).block();
        assertNotNull(result);
    }
}
