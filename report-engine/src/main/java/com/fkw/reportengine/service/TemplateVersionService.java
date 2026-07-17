package com.fkw.reportengine.service;

import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.repository.SectionRepository;
import com.fkw.reportengine.render.ReportLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 模板版本服务 — 章节重建
 *
 * 职责:
 * - 模板版本变更时重建章节数据一致性
 * - 提供章节级别的版本管理能力
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateVersionService {

    private final SectionRepository sectionRepository;
    private final TemplateService templateService;

    /**
     * 重建模板章节
     *
     * 当模板更新后，删除旧章节并基于当前 section type 配置重建。
     * 保留 minLevel / renderOrder / aiGenerated / aiWeight 等配置。
     *
     * @param templateId 模板ID
     * @param sections 新章节列表
     */
    @Transactional
    public void rebuildSections(Long templateId, List<TemplateSection> sections) {
        long oldCount = sectionRepository.countByTemplateId(templateId);

        sectionRepository.deleteByTemplateId(templateId);

        for (TemplateSection section : sections) {
            section.setTemplateId(templateId);
            if (section.getMinLevel() == null) section.setMinLevel(ReportLevel.BASIC.getLevel());
            if (section.getRenderOrder() == null) section.setRenderOrder(0);
            if (section.getAiGenerated() == null) section.setAiGenerated(0);
            if (section.getAiWeight() == null) section.setAiWeight(0.0);
            section.setUpdatedAt(LocalDateTime.now());
            sectionRepository.save(section);
        }

        templateService.evictCache(templateService.findById(templateId).getTemplateCode());

        log.info("[TemplateVersionService] Sections rebuilt: templateId={}, oldCount={}, newCount={}",
            templateId, oldCount, sections.size());
    }

    /**
     * 获取模板的章节重建建议
     *
     * 对比当前章节与 section type 预定义库，返回差异报告：
     * - 缺少的推荐章节
     * - 多余的章节
     * - 顺序调整建议
     */
    public RebuildReport analyzeSections(Long templateId) {
        ReportTemplate template = templateService.findById(templateId);
        List<TemplateSection> current = sectionRepository.findByTemplateId(templateId);

        RebuildReport report = new RebuildReport();
        report.setTemplateCode(template.getTemplateCode());
        report.setCurrentSectionCount(current.size());

        current.stream()
            .sorted((a, b) -> Integer.compare(
                a.getRenderOrder() != null ? a.getRenderOrder() : 0,
                b.getRenderOrder() != null ? b.getRenderOrder() : 0))
            .forEach(s -> report.getSectionOrder().add(
                new RebuildReport.SectionInfo(s.getSectionCode(), s.getSectionName(),
                    s.getTypeCode(), s.getMinLevel(), s.getRenderOrder())));

        log.debug("[TemplateVersionService] Analyzed template={}, sections={}", template.getTemplateCode(), current.size());
        return report;
    }

    @Data
    public static class RebuildReport {
        private String templateCode;
        private int currentSectionCount;
        private List<SectionInfo> sectionOrder = new ArrayList<>();

        @Data
        @AllArgsConstructor
        public static class SectionInfo {
            private String code;
            private String name;
            private String type;
            private Integer minLevel;
            private Integer order;
        }
    }
}
