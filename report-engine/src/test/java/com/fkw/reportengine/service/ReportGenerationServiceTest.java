package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.config.GenerationTimeConfigService;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.config.VisibleTimeExtender;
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

    @InjectMocks
    private ReportGenerationService reportGenerationService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // 默认：仪式感关闭的解析结果（保持原有实时行为），等待期无幂等TTL顺延
        GenerationTimeConfigService.ResolvedResult disabled = new GenerationTimeConfigService.ResolvedResult();
        disabled.setEnabled(false);
        disabled.setReferenceSeconds(0);
        lenient().when(generationTimeConfigService.resolve(any(), any())).thenReturn(disabled);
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

    // ========== 生成时间仪式感 ==========

    private GenerationTimeConfigService.ResolvedResult enabledResolved(int seconds) {
        GenerationTimeConfigService.ResolvedResult r = new GenerationTimeConfigService.ResolvedResult();
        r.setEnabled(true);
        r.setReferenceSeconds(seconds);
        long now = System.currentTimeMillis();
        r.setVisibleTimeOriginal(now + seconds * 1000L);
        r.setVisibleTimeDisplay(now + seconds * 1000L);
        return r;
    }

    @Test
    @DisplayName("submitGenerate: 仪式感开启时状态记录 visibleTimeOriginal/createTime/visibleStatus=no")
    void submit_Enabled_StoresCeremonyFields() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        when(generationTimeConfigService.resolve(any(), any())).thenReturn(enabledResolved(60));

        String taskId = reportGenerationService.submitGenerate(createRequest());

        var status = reportGenerationService.queryStatus(taskId);
        assertNotNull(status.getVisibleTimeOriginal(), "仪式感开启应记录参考可见时刻");
        assertNotNull(status.getCreateTime());
        assertEquals("PENDING", status.getStatus());
        assertEquals("no", status.getVisibleStatus());
    }

    @Test
    @DisplayName("submitGenerate: 仪式感关闭时 visibleTimeOriginal 为 null（完即见）")
    void submit_Disabled_NoVisibleTime() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        String taskId = reportGenerationService.submitGenerate(createRequest());

        var status = reportGenerationService.queryStatus(taskId);
        assertNull(status.getVisibleTimeOriginal(), "仪式感关闭应为完即见");
        assertEquals("no", status.getVisibleStatus());
    }

    @Test
    @DisplayName("submitGenerate: 仪式感开启时顺延幂等TTL（expire 被调用）")
    void submit_Enabled_ExtendsIdempotencyTtl() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        when(generationTimeConfigService.resolve(any(), any())).thenReturn(enabledResolved(60));

        reportGenerationService.submitGenerate(createRequest());

        verify(redisTemplate).expire(startsWith("generate:"), any(Duration.class));
    }

    @Test
    @DisplayName("submitGenerate: 仪式感关闭时不顺延幂等TTL（expire 不被调用）")
    void submit_Disabled_DoesNotExtendIdempotencyTtl() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        reportGenerationService.submitGenerate(createRequest());

        verify(redisTemplate, never()).expire(startsWith("generate:"), any(Duration.class));
    }

    @Test
    @DisplayName("等待期重复提交：幂等命中返回同一taskId，不新建任务（不重复扣能量豆）")
    void submit_IdempotencyHit_NoDuplicateTask() {
        when(valueOperations.get(anyString())).thenReturn("task-existing");

        String taskId = reportGenerationService.submitGenerate(createRequest());

        assertEquals("task-existing", taskId);
        // 幂等命中不进入 createTaskWithLock/deductAndDispatch → 不 set、不重复扣能量豆
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
        verify(generationTimeConfigService, never()).resolve(any(), any());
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

}
