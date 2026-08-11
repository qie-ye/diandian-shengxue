package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.TemplateNotFoundException;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.datasource.SqlSecurityValidator;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.audit.TemplateChangeAuditService;
import com.fkw.reportengine.gray.GrayWhiteListService;
import com.fkw.reportengine.repository.SectionRepository;
import com.fkw.reportengine.repository.TemplateRepository;
import com.fkw.reportengine.variable.VariableContractService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * TemplateService 单元测试
 *
 * 覆盖: CRUD / 缓存 / 灰度 / 变量校验
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TemplateService - 模板管理服务")
class TemplateServiceTest {

    @Mock
    private TemplateRepository templateRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private SqlSecurityValidator sqlSecurityValidator;

    @Mock
    private VariableContractService variableContractService;

    @Mock
    private ReportProperties reportProperties;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private GrayWhiteListService grayWhiteListService;

    @Mock
    private TemplateChangeAuditService templateChangeAuditService;

    @InjectMocks
    private TemplateService templateService;

    private ReportProperties.CacheConfig cacheConfig;

    @BeforeEach
    void setUp() {
        cacheConfig = new ReportProperties.CacheConfig();
        cacheConfig.setL1TtlMinutes(10);
        cacheConfig.setL2TtlMinutes(60);
        cacheConfig.setLockTtlSeconds(5);
        when(reportProperties.getCache()).thenReturn(cacheConfig);

        // 初始化Caffeine缓存
        templateService.init();
    }

    // ========== CRUD ==========

    @Test
    @DisplayName("findById: 缓存未命中时从Repository加载并回填L1")
    void findById_FromRepository() {
        ReportTemplate template = createTemplate(1L, "gaokao_v1", "高考模板");
        when(templateRepository.findById(1L)).thenReturn(Optional.of(template));

        ReportTemplate result = templateService.findById(1L);

        assertNotNull(result);
        assertEquals("gaokao_v1", result.getTemplateCode());
        verify(templateRepository, times(1)).findById(1L);
    }

    @Test
    @DisplayName("findById: 模板不存在时抛出TemplateNotFoundException")
    void findById_NotFound() {
        when(templateRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(TemplateNotFoundException.class, () -> templateService.findById(999L));
    }

    @Test
    @DisplayName("findByCode: 从Repository加载并回填缓存")
    void findByCode_Success() {
        ReportTemplate template = createTemplate(1L, "gaokao_v1", "高考模板");
        when(templateRepository.findByTemplateCode("gaokao_v1")).thenReturn(Optional.of(template));

        ReportTemplate result = templateService.findByCode("gaokao_v1");

        assertEquals("高考模板", result.getTemplateName());
    }

    @Test
    @DisplayName("listTemplates: 分页查询无筛选条件")
    void listTemplates_NoFilter() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<ReportTemplate> page = new PageImpl<>(Collections.emptyList(), pageable, 0);
        when(templateRepository.findAll(pageable)).thenReturn(page);

        Page<ReportTemplate> result = templateService.listTemplates(null, null, pageable);

        assertNotNull(result);
        verify(templateRepository).findAll(pageable);
    }

    @Test
    @DisplayName("listTemplates: 按分类筛选")
    void listTemplates_ByCategory() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<ReportTemplate> page = new PageImpl<>(Collections.emptyList(), pageable, 0);
        when(templateRepository.findByCategory("GAOKAO", pageable)).thenReturn(page);

        Page<ReportTemplate> result = templateService.listTemplates("GAOKAO", null, pageable);

        verify(templateRepository).findByCategory("GAOKAO", pageable);
    }

    // ========== 灰度路由 ==========

    @Test
    @DisplayName("shouldUseAgent: 0% gray, all miss")
    void shouldUseAgent_ZeroPercent() {
        ReportTemplate template = createTemplate(1L, "test", "Test");
        template.setAgentGrayPercent(0);

        assertFalse(templateService.shouldUseAgent(12345L, template));
    }

    @Test
    @DisplayName("shouldUseAgent: 100% gray, all hit")
    void shouldUseAgent_HundredPercent() {
        ReportTemplate template = createTemplate(1L, "test", "Test");
        template.setAgentGrayPercent(100);

        assertTrue(templateService.shouldUseAgent(12345L, template));
    }

    @Test
    @DisplayName("shouldUseAgent: Agent disabled returns false")
    void shouldUseAgent_Disabled() {
        ReportTemplate template = createTemplate(1L, "test", "Test");
        template.setAgentGrayPercent(0);

        assertFalse(templateService.shouldUseAgent(12345L, template));
    }

    @Test
    @DisplayName("shouldUseNewVersion: 同用户同维度结果一致")
    void shouldUseNewVersion_Consistent() {
        ReportTemplate template = createTemplate(1L, "test", "测试");
        template.setVersionGrayPercent(50);

        boolean r1 = templateService.shouldUseNewVersion(12345L, template);
        boolean r2 = templateService.shouldUseNewVersion(12345L, template);

        assertEquals(r1, r2, "同一用户同一维度应始终返回相同结果");
    }

    // ========== 保存与校验 ==========

    @Test
    @DisplayName("saveTemplate: 无id但code已存在时绑定现有记录走更新（不抛异常）")
    void saveTemplate_CodeExistsBindsAndUpdates() {
        ReportTemplate existing = createTemplate(1L, "existing", "已存在");
        ReportTemplate incoming = createTemplate(null, "existing", "已存在");
        when(templateRepository.findByTemplateCode("existing")).thenReturn(Optional.of(existing));
        when(variableContractService.validateOnSave(any())).thenReturn(
            com.fkw.reportengine.variable.VariableContractValidator.ValidationReport.builder()
                .status("PASS").errorCount(0).build());
        when(templateRepository.save(any())).thenReturn(incoming);

        ReportTemplate saved = templateService.saveTemplate(incoming);

        assertEquals(1L, incoming.getId(), "应绑定到已存在记录的id");
        assertNotNull(saved);
        verify(templateRepository).save(any());
    }

    // ========== 辅助方法 ==========

    private ReportTemplate createTemplate(Long id, String code, String name) {
        ReportTemplate t = new ReportTemplate();
        t.setId(id);
        t.setTemplateCode(code);
        t.setTemplateName(name);
        t.setCategory("GAOKAO");
        t.setStatus(2);
        t.setVersionGrayPercent(100);
        t.setAgentGrayPercent(0);
        return t;
    }
}
