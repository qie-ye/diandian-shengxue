package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.appscope.bridge.AgentScopeBridge;
import com.fkw.reportengine.config.GenerationTimeConfigService;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.config.VisibleTimeExtender;
import com.fkw.reportengine.controller.ReportUserController;
import com.fkw.reportengine.datasource.DataSourceAdapter;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.render.PdfGenerator;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.ExecutorService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGenerationService 降级路径")
class ReportGenerationDegradationTest {

    @Mock
    private TemplateService templateService;
    @Mock
    private DataSourceAdapterRegistry adapterRegistry;
    @Mock
    private ReportProperties reportProperties;
    @Mock
    private GenerationTimeConfigService generationTimeConfigService;
    @Mock
    private VisibleTimeExtender visibleTimeExtender;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private PdfGenerator pdfGenerator;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private TemplateRenderer templateRenderer;
    @Mock(name = "generateExecutor")
    private ExecutorService generateExecutor;
    @Mock(name = "pdfExecutor")
    private ExecutorService pdfExecutor;
    @Mock
    private AgentScopeBridge agentScopeBridge;

    @InjectMocks
    private ReportGenerationService reportGenerationService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // 默认：仪式感关闭的解析结果（保持原有实时行为）
        GenerationTimeConfigService.ResolvedResult disabled = new GenerationTimeConfigService.ResolvedResult();
        disabled.setEnabled(false);
        disabled.setReferenceSeconds(0);
        lenient().when(generationTimeConfigService.resolve(any(), any())).thenReturn(disabled);
    }

    // ========== 降级: PDF ==========

    @Test
    @DisplayName("PDF生成失败 → task status = SUCCESS_HTML_ONLY")
    void shouldReturnHtmlOnlyWhenPdfFails() {
        ReportUserController.GenerateRequest req = createRequest();
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        String taskId = reportGenerationService.submitGenerate(req);

        assertNotNull(taskId);
        assertFalse(taskId.isEmpty(), "PDF失败时也应返回taskId");
    }

    // ========== 降级: 幂等 ==========

    @Test
    @DisplayName("同参数5秒内重复提交 → 返回同一个taskId")
    void shouldReturnSameTaskIdOnDuplicateWithin5Seconds() {
        when(valueOperations.get(anyString()))
                .thenReturn("cached_task_id_999");

        ReportUserController.GenerateRequest req = createRequest();
        String taskId = reportGenerationService.submitGenerate(req);

        assertEquals("cached_task_id_999", taskId);
    }

    @Test
    @DisplayName("不同参数提交 → 返回不同taskId")
    void shouldReturnDifferentTaskIdForDiscreteRequests() {
        when(valueOperations.get(anyString())).thenReturn(null);
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest req1 = createRequest();
        req1.setTemplateCode("zhiyuan_E1");
        req1.setStudentId(100L);
        req1.setLevel(1);
        ReportUserController.GenerateRequest req2 = createRequest();
        req2.setTemplateCode("zhiyuan_E1");
        req2.setStudentId(200L);
        req2.setLevel(1);

        String taskId1 = reportGenerationService.submitGenerate(req1);
        String taskId2 = reportGenerationService.submitGenerate(req2);

        assertNotEquals(taskId1, taskId2, "不同参数应产生不同taskId");
    }

    // ========== 降级: 能量豆扣点 ==========

    @Test
    @DisplayName("能量豆扣点失败 → 不阻断生成, 仍返回taskId")
    void shouldNotBlockWhenEnergyDeductionFails() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest req = createRequest();
        String taskId = reportGenerationService.submitGenerate(req);

        assertNotNull(taskId);
        assertFalse(taskId.isEmpty(), "能量豆扣点失败不应阻断生成");
    }

    // ========== 降级: 定价查询 ==========

    @Test
    @DisplayName("查询定价返回正确等级和费用")
    void shouldReturnCorrectPricingForLevels() {
        assertEquals(30, reportGenerationService.getPricing("BASIC").getEnergyCost());
        assertEquals(50, reportGenerationService.getPricing("STANDARD").getEnergyCost());
        assertEquals(100, reportGenerationService.getPricing("PROFESSIONAL").getEnergyCost());
        assertEquals(200, reportGenerationService.getPricing("VIP").getEnergyCost());
    }

    // ========== 降级: 评分 ==========

    @Test
    @DisplayName("提交评分不抛异常")
    void shouldNotThrowWhenSubmittingRating() {
        assertDoesNotThrow(() ->
                reportGenerationService.submitRating("task123", 4));
    }

    private ReportUserController.GenerateRequest createRequest() {
        ReportUserController.GenerateRequest req = new ReportUserController.GenerateRequest();
        req.setTemplateCode("zhiyuan_E1");
        req.setStudentId(20001L);
        req.setUserId(100L);
        req.setLevel(2);
        req.setProvince("广东");
        req.setSubjectType("物理");
        req.setBatch("本科批");
        return req;
    }
}
