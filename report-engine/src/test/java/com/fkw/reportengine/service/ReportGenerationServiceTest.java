package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.common.ApiException;
import com.fkw.reportengine.config.GenerationTimeConfigService;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.config.VisibleTimeExtender;
import com.fkw.reportengine.controller.ReportUserController;
import com.fkw.reportengine.datasource.DataSourceAdapterRegistry;
import com.fkw.reportengine.entity.ReportGenerationLog;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.render.PdfGenerator;
import com.fkw.reportengine.render.TemplateRenderer;
import com.fkw.reportengine.repository.ReportGenerationLogRepository;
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
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    private ReportGenerationLogRepository generationLogRepository;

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
        // generationLogRepository 是 @Autowired(required=false) 字段（非构造注入），
        // @InjectMocks 走构造注入后不会自动注入该字段，需手动设置；
        // objectMapper 保持真实实例（字段初始化 new ObjectMapper()），getAspirations 测试用真实 JSON 快照解析
        ReflectionTestUtils.setField(reportGenerationService, "generationLogRepository", generationLogRepository);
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

    @Test
    @DisplayName("改选科/改定位后重提：幂等key必须变化（生成新报告，不被旧taskId吞掉）")
    void submit_ChangedSubjectOrSxpg_DifferentIdempotencyKey() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        // 第一次提交：选科=物理+化学+生物，定位快照 position=冲
        ReportUserController.GenerateRequest first = createRequest();
        first.setSubjectCombination("物理+化学+生物");
        first.setStudent(java.util.Map.of("totalScore", 580));
        first.setSxpg(java.util.Map.of("position", "冲"));
        reportGenerationService.submitGenerate(first);

        // 第二次提交：同学生同模板同level，仅改选科+定位 → 幂等 key 必须不同
        ReportUserController.GenerateRequest second = createRequest();
        second.setSubjectCombination("物理+化学+地理");
        second.setStudent(java.util.Map.of("totalScore", 580));
        second.setSxpg(java.util.Map.of("position", "稳"));
        reportGenerationService.submitGenerate(second);

        org.mockito.ArgumentCaptor<String> keyCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(valueOperations, atLeast(2)).set(keyCaptor.capture(), anyString(), any(Duration.class));
        java.util.List<String> genKeys = keyCaptor.getAllValues().stream()
                .filter(k -> k.startsWith("generate:"))
                .toList();
        assertEquals(2, genKeys.size(), "应有两次幂等key写入（saveTaskStatus 的 TASK_KEY_PREFIX 键不计入）");
        assertNotEquals(genKeys.get(0), genKeys.get(1),
                "改选科/定位后幂等key必须变化，否则新请求会被旧taskId吞掉（列表遗漏+旧内容）");
    }

    @Test
    @DisplayName("同数据重提：幂等key不变（保留防重复扣豆语义）")
    void submit_SameData_SameIdempotencyKey() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest first = createRequest();
        first.setSubjectCombination("物理+化学+生物");
        first.setStudent(java.util.Map.of("totalScore", 580));
        first.setSxpg(java.util.Map.of("position", "冲"));
        reportGenerationService.submitGenerate(first);
        reportGenerationService.submitGenerate(first);

        org.mockito.ArgumentCaptor<String> keyCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(valueOperations, atLeast(2)).set(keyCaptor.capture(), anyString(), any(Duration.class));
        java.util.List<String> genKeys = keyCaptor.getAllValues().stream()
                .filter(k -> k.startsWith("generate:"))
                .toList();
        assertEquals(2, genKeys.size());
        assertEquals(genKeys.get(0), genKeys.get(1), "相同数据重提应命中同一幂等key");
    }

    @Test
    @DisplayName("同数据换报告名再生成：幂等key必须变化（换名生成新报告不被吞）")
    void submit_SameData_DifferentTitle_DifferentIdempotencyKey() {
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        ReportUserController.GenerateRequest first = createRequest();
        first.setSubjectCombination("物理+化学+生物");
        first.setReportTitle("A计划");
        reportGenerationService.submitGenerate(first);

        // 同数据（同选科/同快照），仅换报告名 → 应生成新报告而非被旧 taskId 吞掉
        ReportUserController.GenerateRequest second = createRequest();
        second.setSubjectCombination("物理+化学+生物");
        second.setReportTitle("B计划");
        reportGenerationService.submitGenerate(second);

        org.mockito.ArgumentCaptor<String> keyCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(valueOperations, atLeast(2)).set(keyCaptor.capture(), anyString(), any(Duration.class));
        java.util.List<String> genKeys = keyCaptor.getAllValues().stream()
                .filter(k -> k.startsWith("generate:"))
                .toList();
        assertEquals(2, genKeys.size());
        assertNotEquals(genKeys.get(0), genKeys.get(1), "换报告名再生成应命中不同幂等key");
    }

    // ========== 页脚免责声明防遮挡（renderHtml 注入 @media screen 底部预留） ==========

    @Test
    @DisplayName("injectFooterClearance: 有 </head> 时在 </head> 前注入防遮挡样式")
    void injectFooterClearance_HeadPresent_InsertsBeforeHead() throws Exception {
        String html = "<html><head><style>.x{}</style></head><body>报告正文</body></html>";
        String result = invokeInjectFooterClearance(html);
        assertTrue(result.contains("@media screen"), "应注入 @media screen 媒体查询");
        assertTrue(result.contains("padding-bottom: 128px"), "应为 body 预留 128px 底部空间");
        assertTrue(result.indexOf("@media screen") < result.indexOf("</head>"),
                "样式应注入到 </head> 之前（保证优先级高于模板自带样式）");
        assertTrue(result.endsWith("</html>"), "不应破坏文档结构");
    }

    @Test
    @DisplayName("injectFooterClearance: 无 </head> 时降级到 </body> 前注入")
    void injectFooterClearance_NoHead_InsertsBeforeBody() throws Exception {
        String html = "<html><body>报告正文</body></html>";
        String result = invokeInjectFooterClearance(html);
        assertTrue(result.contains("@media screen"));
        assertTrue(result.indexOf("@media screen") < result.indexOf("</body>"));
    }

    @Test
    @DisplayName("injectFooterClearance: 空串/无标记时不重复注入且原样返回")
    void injectFooterClearance_EmptyOrNoAnchor_ReturnsAsIs() throws Exception {
        assertEquals("", invokeInjectFooterClearance(""));
        String plain = "报告正文";
        assertEquals(plain + "<style>\n"
                + "/* 报告页脚防遮挡：为宿主页底部固定操作栏（下载PDF/转发邮箱）预留空间，免责声明完整可见 */\n"
                + "@media screen {\n"
                + "  body { padding-bottom: 128px; }\n"
                + "}\n"
                + "</style>\n", invokeInjectFooterClearance(plain));
    }

    @Test
    @DisplayName("injectFooterClearance: 已注入过（幂等标记命中）时原样返回，不重复注入")
    void injectFooterClearance_AlreadyInjected_ReturnsAsIs() throws Exception {
        String html = "<html><head>/* 报告页脚防遮挡 */</head><body>报告正文</body></html>";
        assertEquals(html, invokeInjectFooterClearance(html));
    }

    private String invokeInjectFooterClearance(String html) throws Exception {
        java.lang.reflect.Method m =
                ReportGenerationService.class.getDeclaredMethod("injectFooterClearance", String.class);
        m.setAccessible(true);
        return (String) m.invoke(reportGenerationService, html);
    }

    // ========== D1 界面优化（导航等距 + 隐藏状态标签 + 免责声明字号） ==========

    @Test
    @DisplayName("injectD1UiFix: 有 </head> 时注入导航/标签/免责声明样式")
    void injectD1UiFix_HeadPresent_InsertsBeforeHead() throws Exception {
        String html = "<html><head><style>.x{}</style></head><body>报告正文</body></html>";
        String result = invokeInjectD1UiFix(html);
        assertTrue(result.contains(".nav-inner{justify-content:space-between;gap:10px;}"),
                "应注入顶部导航等距分布样式");
        assertTrue(result.contains(".tag-info{display:none;}"), "应隐藏卡片右上角状态标签");
        assertTrue(result.contains(".footer-note{font-size:11px;color:#64748b;}"), "应放大免责声明字号");
        assertTrue(result.indexOf(".nav-inner{justify-content:space-between") < result.indexOf("</head>"),
                "样式应注入到 </head> 之前");
        assertTrue(result.endsWith("</html>"), "不应破坏文档结构");
    }

    @Test
    @DisplayName("injectD1UiFix: 无 </head> 时降级到 </body> 前注入")
    void injectD1UiFix_NoHead_InsertsBeforeBody() throws Exception {
        String html = "<html><body>报告正文</body></html>";
        String result = invokeInjectD1UiFix(html);
        assertTrue(result.contains(".tag-info{display:none;}"));
        assertTrue(result.indexOf(".tag-info{display:none;}") < result.indexOf("</body>"));
    }

    @Test
    @DisplayName("injectD1UiFix: 无标记的纯文本追加在末尾")
    void injectD1UiFix_PlainAppends() throws Exception {
        String plain = "报告正文";
        assertEquals(plain + "<style>\n"
                + "/* 报告界面优化：顶部导航等距分布；隐藏卡片右上角状态标签；免责声明字号便于阅读 */\n"
                + ".nav-inner{justify-content:space-between;gap:10px;}\n"
                + ".tag-info{display:none;}\n"
                + ".footer-note{font-size:11px;color:#64748b;}\n"
                + "</style>\n", invokeInjectD1UiFix(plain));
    }

    @Test
    @DisplayName("injectD1UiFix: 已注入过（幂等标记命中）时原样返回")
    void injectD1UiFix_AlreadyInjected_ReturnsAsIs() throws Exception {
        String html = "<html><head>/* 报告界面优化 */</head><body>报告正文</body></html>";
        assertEquals(html, invokeInjectD1UiFix(html));
    }

    private String invokeInjectD1UiFix(String html) throws Exception {
        java.lang.reflect.Method m =
                ReportGenerationService.class.getDeclaredMethod("injectD1UiFix", String.class);
        m.setAccessible(true);
        return (String) m.invoke(reportGenerationService, html);
    }

    // ========== 历史报告「查看对应志愿表」：getAspirations ==========

    @Test
    @DisplayName("getAspirations: 从 aspirationList.aspirations 扁平化映射 + 冲稳保计数")
    void getAspirations_ReadsAspirationList_FlattensAndCounts() throws Exception {
        ReportGenerationLog log = new ReportGenerationLog();
        // 真实快照 JSON：志愿表实际在 aspirationList.aspirations；顶层 aspirations 放占位数据验证不再读取；
        // aspirationList 行携带 data-asset 补全后的完整字段（collegeLogo/majorGroupCode/province/tags/mgSort/isHandMove/admissionProbability）
        log.setDataContextSnapshot("""
            {
              "aspirations": "should-be-ignored-top-level",
              "aspirationList": {
                "aspirations": [
                  {
                    "universityName": "清华大学",
                    "universityCode": "10003",
                    "collegeLogo": "https://logo.example.com/tsinghua.png",
                    "majorGroupCode": "01",
                    "province": "北京",
                    "tags": "985/211/双一流",
                    "cwbType": "CHONG",
                    "cwbSort": 1,
                    "isAdjust": true,
                    "mgSort": 3,
                    "isHandMove": true,
                    "admissionProbability": 35.5,
                    "majors": [
                      {"majorName": "计算机类", "majorCode": "M001", "majorSort": 0, "history": [{"year": 2024, "planNum": 120, "maxRank": 3000}]}
                    ]
                  }
                ]
              },
              "majorHistory": {
                "majors": [
                  {"majorCode": "M001", "history": [2024, 2023]}
                ]
              },
              "province": "湖南",
              "subjectCombination": "物理+化学,生物",
              "student": {
                "score": 623,
                "province": "湖南",
                "provinceRule": {
                  "batch": "本科批",
                  "aspirationType": "普通类",
                  "aspirationNum": 45
                }
              }
            }
            """);
        when(generationLogRepository.findByTaskId("task-1")).thenReturn(Optional.of(log));

        Map<String, Object> result = reportGenerationService.getAspirations("task-1");

        // 考生头部信息（供"分析报告/志愿表"顶部展示）
        assertEquals("普通类", result.get("aspirationCategory"));
        assertEquals("湖南", result.get("enrollArea"));
        assertEquals(623, result.get("score"));
        assertEquals("物理", result.get("primarySubject"));
        assertEquals("化学,生物", result.get("secondarySubject"));
        assertEquals(1, result.get("filledNum"));
        assertEquals(45, result.get("fillableNum"));
        assertEquals("本科批", result.get("batch"));

        // 扁平化后的志愿行
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> flat = (List<Map<String, Object>>) result.get("aspirations");
        assertEquals(1, flat.size());
        Map<String, Object> flatRow = flat.get(0);
        assertEquals("清华大学", flatRow.get("collegeName"));
        assertEquals("10003", flatRow.get("enrollmentCode"));
        assertEquals("CHONG", flatRow.get("cwbType"));
        assertEquals(true, flatRow.get("isAdjust"));
        // 透传 data-asset 补全字段
        assertEquals("https://logo.example.com/tsinghua.png", flatRow.get("collegeLogo"));
        assertEquals("01", flatRow.get("majorGroupCode"));
        assertEquals("北京", flatRow.get("province"));
        assertEquals("985/211/双一流", flatRow.get("tags"));
        assertEquals(3, flatRow.get("mgSort"));
        assertEquals(true, flatRow.get("isHandMove"));
        assertEquals(35.5, flatRow.get("admissionProbability"));
        // majors 透传 majorSort + history（data-asset 已提供，不再用 majorHistory 兜底覆盖）
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> flatMajors = (List<Map<String, Object>>) flatRow.get("majors");
        assertEquals(1, flatMajors.size());
        assertEquals(0, flatMajors.get(0).get("majorSort"));
        assertEquals(List.of(Map.of("year", 2024, "planNum", 120, "maxRank", 3000)), flatMajors.get(0).get("history"));
        // 冲稳保计数
        assertEquals(1, result.get("cwbTotal"));
        assertEquals(1, result.get("chongNum"));
        assertEquals(0, result.get("wenNum"));
        assertEquals(0, result.get("baoNum"));
    }

    @Test
    @DisplayName("getAspirations: aspirationList 缺失时返回空志愿列表而非顶层 aspirations")
    void getAspirations_AspirationListAbsent_ReturnsEmpty() throws Exception {
        ReportGenerationLog log = new ReportGenerationLog();
        // 顶层有 aspirations 数据但不应被使用（志愿表应从 aspirationList 读取）
        log.setDataContextSnapshot("""
            {
              "aspirations": [{"universityName": "不应读取"}]
            }
            """);
        when(generationLogRepository.findByTaskId("task-2")).thenReturn(Optional.of(log));

        Map<String, Object> result = reportGenerationService.getAspirations("task-2");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> flat = (List<Map<String, Object>>) result.get("aspirations");
        assertTrue(flat.isEmpty(), "志愿表应从 aspirationList 读取，顶层 aspirations 不应被使用");
        assertEquals(0, result.get("cwbTotal"));
        assertEquals(0, result.get("chongNum"));
    }

    // ========== 志愿为空拦截：validateAspirationsNotEmpty ==========

    @Test
    @DisplayName("validateAspirationsNotEmpty: aspirationList 为空 → 报 ASPIRATION_EMPTY 错误")
    void validateAspirationsNotEmpty_Empty_Errors() throws Exception {
        Map<String, Object> dc = new HashMap<>();
        dc.put("aspirationList", Map.of("aspirations", List.of()));
        Mono<Map<String, Object>> mono = invokeValidateAspirationsNotEmpty("task-empty", dc);
        ApiException ex = assertThrows(ApiException.class, mono::block, "空志愿应触发 ASPIRATION_EMPTY 错误");
        assertEquals(10906, ex.getCode());
        assertTrue(ex.getMessage().contains("志愿表为空"));
    }

    @Test
    @DisplayName("validateAspirationsNotEmpty: aspirationList 有数据 → 正常通过")
    void validateAspirationsNotEmpty_NonEmpty_Passes() throws Exception {
        Map<String, Object> dc = new HashMap<>();
        dc.put("aspirationList", Map.of("aspirations", List.of(Map.of("universityName", "浙江大学"))));
        Map<String, Object> result = invokeValidateAspirationsNotEmpty("task-ok", dc).block();
        assertNotNull(result);
        assertSame(dc, result);
    }

    @Test
    @DisplayName("validateAspirationsNotEmpty: 无 aspirationList（非志愿模板）→ 不拦截")
    void validateAspirationsNotEmpty_NoAspirationList_Passes() throws Exception {
        Map<String, Object> dc = new HashMap<>();
        dc.put("scores", List.of());
        Map<String, Object> result = invokeValidateAspirationsNotEmpty("task-other", dc).block();
        assertNotNull(result);
        assertSame(dc, result);
    }

    @SuppressWarnings("unchecked")
    private Mono<Map<String, Object>> invokeValidateAspirationsNotEmpty(String taskId, Map<String, Object> dc) throws Exception {
        java.lang.reflect.Method m = ReportGenerationService.class.getDeclaredMethod(
                "validateAspirationsNotEmpty", String.class, Map.class);
        m.setAccessible(true);
        return (Mono<Map<String, Object>>) m.invoke(reportGenerationService, taskId, dc);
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
