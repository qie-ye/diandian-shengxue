package com.fkw.reportengine.service;

import com.fkw.common.ApiException;
import com.fkw.common.ErrorCode;
import com.fkw.reportengine.entity.SectionType;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.repository.SectionRepository;
import com.fkw.reportengine.repository.SectionTypeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 模板自动配置器 — 运营选 Section Type 后自动填充配置
 *
 * 对齐 模板配置文档 §3.1 的设计:
 *   运营选 Type → 系统自动注入 Prompt / Schema / 校验 / 兜底 / HTML 模板
 *   运营只需关心: 节标题 + 渲染级别 + 顺序
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateAutoConfigurator {

    private final SectionTypeRepository sectionTypeRepository;
    private final SectionRepository sectionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 根据 Section Type 自动配置 TemplateSection
     *
     * @param templateId    模板ID
     * @param sectionCode   节代码（如 "ai_advice_1"）
     * @param typeCode      Section Type 代码（如 "ai_advice"）
     * @param sectionName   节标题（运营自定义）
     * @param minLevel      最低渲染级别 (1=BASIC, 2=STANDARD, 3=PROFESSIONAL, 4=VIP)
     * @param renderOrder   渲染顺序
     * @return 自动配置好的 TemplateSection
     */
    public TemplateSection autoConfigure(
            Long templateId,
            String sectionCode,
            String typeCode,
            String sectionName,
            Integer minLevel,
            int renderOrder) {

        SectionType type = sectionTypeRepository.findById(typeCode)
                .orElseThrow(() -> new ApiException(ErrorCode.TEMPLATE_NOT_FOUND.getCode(),
                        "无效的 Section Type: " + typeCode));

        TemplateSection section = new TemplateSection();
        section.setTemplateId(templateId);
        section.setSectionCode(sectionCode);
        section.setSectionName(sectionName != null ? sectionName : type.getTypeName());
        section.setTypeCode(typeCode);
        section.setMinLevel(minLevel != null ? minLevel : 1);
        section.setRenderOrder(renderOrder);
        section.setCreatedAt(LocalDateTime.now());
        section.setUpdatedAt(LocalDateTime.now());

        // AI 类型自动填充
        if (type.isAiType()) {
            section.setAiGenerated(1);
            section.setAiWeight(1.0);
        } else {
            section.setAiGenerated(0);
            section.setAiWeight(0.0);
        }

        // 将 SectionType 的默认配置打包到 customConfig JSON
        section.setCustomConfig(buildCustomConfig(type));

        TemplateSection saved = sectionRepository.save(section);

        log.info("[AutoConfigurator] section configured: templateId={}, sectionCode={}, type={}, ai={}",
                templateId, sectionCode, typeCode, section.getAiGenerated() == 1);

        return saved;
    }

    /**
     * 将 SectionType 的配置打包为 JSON 存入 TemplateSection.customConfig
     */
    private String buildCustomConfig(SectionType type) {
        try {
            Map<String, Object> config = new java.util.LinkedHashMap<>();
            config.put("typeCode", type.getTypeCode());
            config.put("typeName", type.getTypeName());
            config.put("category", type.getCategory());
            if (type.isAiType()) {
                config.put("systemPrompt", type.getDefaultPrompt());
                config.put("outputSchema", type.getOutputSchema());
                config.put("modelConfig", type.getModelConfig());
                config.put("validationRules", type.getValidationRules());
                config.put("fallbackText", type.getFallbackText());
            }
            if (type.getDefaultHtml() != null) {
                config.put("defaultHtml", type.getDefaultHtml());
            }
            if (type.getRequiredVariables() != null) {
                config.put("requiredVariables", type.getRequiredVariables());
            }
            return objectMapper.writeValueAsString(config);
        } catch (Exception e) {
            log.warn("[AutoConfigurator] failed to build customConfig: {}", e.getMessage());
            return "{}";
        }
    }

    /**
     * 获取所有可用的 Section Type（供管理后台下拉选择）
     */
    public java.util.List<SectionType> getAvailableTypes() {
        return sectionTypeRepository.findAll();
    }

    /**
     * 按分类获取 Section Type
     */
    public java.util.List<SectionType> getTypesByCategory(String category) {
        return sectionTypeRepository.findByCategory(category);
    }
}
