package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.controller.ReportUserController;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportTemplate;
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

import java.time.Duration;
import java.util.concurrent.ExecutorService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGenerationService")
class ReportGenerationServiceTest {

    @Mock
    private TemplateService templateService;

    @Mock
    private DataSourceAdapterRegistry adapterRegistry;

    @Mock
    private ReportProperties reportProperties;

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

    @InjectMocks
    private ReportGenerationService reportGenerationService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    // ========== Task Submission ==========

    @Test
    @DisplayName("submitGenerate: creates task and returns taskId")
    void submitGenerate_Success() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest request = createRequest();
        String taskId = reportGenerationService.submitGenerate(request);

        assertNotNull(taskId);
        assertFalse(taskId.isEmpty());
    }

    // ========== Idempotency ==========

    @Test
    @DisplayName("submitGenerate: duplicate within 5s returns same taskId")
    void submitGenerate_Idempotent() {
        when(valueOperations.get(anyString())).thenReturn("existing_task_id_12345");

        ReportUserController.GenerateRequest request = createRequest();
        String taskId = reportGenerationService.submitGenerate(request);

        assertEquals("existing_task_id_12345", taskId);
    }

    // ========== Degrade Path ==========

    @Test
    @DisplayName("submitGenerate: works when Redis is available")
    void submitGenerate_RedisAvailable() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest request = createRequest();

        assertDoesNotThrow(() -> reportGenerationService.submitGenerate(request));
    }

    // ========== Helpers ==========

    private ReportUserController.GenerateRequest createRequest() {
        ReportUserController.GenerateRequest req = new ReportUserController.GenerateRequest();
        req.setTemplateCode("gaokao_v1");
        req.setStudentId(20001L);
        req.setUserId(100L);
        req.setLevel(2);
        req.setProvince("Beijing");
        req.setSubjectType("Physics+Chemistry+Biology");
        return req;
    }

    @SuppressWarnings("unused")
    private ReportTemplate createTemplate() {
        ReportTemplate t = new ReportTemplate();
        t.setId(1L);
        t.setTemplateCode("gaokao_v1");
        t.setTemplateName("Gaokao Report Template");
        t.setHtmlContent("<html><body>${student.name}</body></html>");
        t.setStatus(2);
        t.setVersionGrayPercent(100);
        t.setAgentGrayPercent(0);
        return t;
    }
}
