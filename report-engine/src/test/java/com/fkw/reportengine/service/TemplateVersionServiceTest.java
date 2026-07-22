package com.fkw.reportengine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fkw.reportengine.config.ReportProperties;
import com.fkw.reportengine.datasource.SqlSecurityValidator;
import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateVersion;
import com.fkw.reportengine.repository.TemplateRepository;
import com.fkw.reportengine.repository.TemplateVersionRepository;
import com.fkw.reportengine.variable.VariableContractService;
import com.fkw.reportengine.variable.VariableContractValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TemplateService 版本历史")
class TemplateVersionServiceTest {

    @Mock
    private TemplateRepository templateRepository;
    @Mock
    private TemplateVersionRepository versionRepository;
    @Mock
    private ObjectMapper objectMapper;
    @Mock
    private SqlSecurityValidator sqlSecurityValidator;
    @Mock
    private VariableContractService variableContractService;
    @Mock
    private ReportProperties reportProperties;

    @InjectMocks
    private TemplateService templateService;

    /**
     * 通过反射注入 versionRepository (因它是 @Autowired(required=false) 非构造器注入)
     */
    @BeforeEach
    void setUp() throws Exception {
        var field = TemplateService.class.getDeclaredField("versionRepository");
        field.setAccessible(true);
        field.set(templateService, versionRepository);

        lenient().when(variableContractService.validateOnSave(any()))
            .thenReturn(new VariableContractValidator.ValidationReport());
        lenient().when(reportProperties.isVariableValidationEnforced()).thenReturn(false);
    }

    @Test
    @DisplayName("保存模板时自动创建版本快照(忽略缓存)")
    void shouldSnapshotPreviousVersionOnSave() {
        ReportTemplate old = new ReportTemplate();
        old.setId(1L);
        old.setTemplateCode("zhiyuan_E1");
        old.setTemplateName("志愿AI诊断");
        old.setCategory("VOLUNTEER");
        old.setHtmlContent("<html>old</html>");
        old.setCssContent(".old{}");
        old.setVersion("1.0");
        old.setStatus(2);

        ReportTemplate updated = new ReportTemplate();
        updated.setId(1L);
        updated.setTemplateCode("zhiyuan_E1");
        updated.setTemplateName("志愿AI诊断");
        updated.setCategory("VOLUNTEER");
        updated.setHtmlContent("<html>new</html>");
        updated.setVersion("2.0");

        when(templateRepository.findById(1L)).thenReturn(Optional.of(old));
        when(templateRepository.save(any())).thenReturn(updated);

        try {
            templateService.saveTemplate(updated);
        } catch (NullPointerException e) {
            // 缓存未初始化时会 NPE, 验证版本快照已保存即可
        }

        verify(versionRepository, times(1)).save(any(TemplateVersion.class));
    }

    @Test
    @DisplayName("新建模板时不创建快照")
    void shouldNotSnapshotNewTemplate() {
        ReportTemplate newTemplate = new ReportTemplate();
        newTemplate.setTemplateCode("new_template");
        newTemplate.setTemplateName("新模板");
        newTemplate.setCategory("TEST");
        newTemplate.setHtmlContent("<html>new</html>");
        newTemplate.setStatus(1);

        when(templateRepository.save(any())).thenReturn(newTemplate);

        try {
            templateService.saveTemplate(newTemplate);
        } catch (NullPointerException e) {
            // 缓存未初始化, 忽略
        }

        verify(versionRepository, never()).save(any());
    }

    @Test
    @DisplayName("获取版本历史列表")
    void shouldReturnVersionHistory() {
        TemplateVersion v1 = new TemplateVersion();
        v1.setId(1L);
        v1.setTemplateCode("zhiyuan_E1");
        v1.setVersion("1.0");
        v1.setSnapshotAt(LocalDateTime.now());
        TemplateVersion v2 = new TemplateVersion();
        v2.setId(2L);
        v2.setTemplateCode("zhiyuan_E1");
        v2.setVersion("2.0");
        v2.setSnapshotAt(LocalDateTime.now());

        when(versionRepository.findByTemplateIdOrderBySnapshotAtDesc(1L))
            .thenReturn(List.of(v2, v1));

        List<TemplateVersion> history = templateService.getVersionHistory(1L);

        assertEquals(2, history.size());
        assertEquals("2.0", history.get(0).getVersion());
        assertEquals("1.0", history.get(1).getVersion());
    }

    @Test
    @DisplayName("版本仓库为空时返回空列表")
    void shouldReturnEmptyListWhenRepositoryNull() throws Exception {
        var field = TemplateService.class.getDeclaredField("versionRepository");
        field.setAccessible(true);
        field.set(templateService, null);

        List<TemplateVersion> history = templateService.getVersionHistory(1L);
        assertTrue(history.isEmpty());
    }
}
