package com.fkw.reportengine.render;

import com.fkw.reportengine.entity.ReportTemplate;
import com.fkw.reportengine.entity.TemplateSection;
import com.fkw.reportengine.repository.SectionRepository;
import com.fkw.reportengine.service.TemplateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 多级付费渲染器
 *
 * 核心规则（文档§5.4）:
 * section.minLevel <= userLevel 时渲染该节
 *
 * 四级付费体系:
 *   BASIC(1)        → data_table + static_header/footer (AI=0%)
 *   STANDARD(2)     → + ai_analysis (AI~25%)
 *   PROFESSIONAL(3) → + ai_advice (AI~35%)
 *   VIP(4)          → 全部 + ai_policy (AI~45%)
 */
@Slf4j
@Component
public class MultiLevelRenderer {

    private final TemplateService templateService;
    private final SectionRepository sectionRepository;

    /**
     * @param templateService 模板服务
     * @param sectionRepository Section仓库
     */
    public MultiLevelRenderer(TemplateService templateService,
                             SectionRepository sectionRepository) {
        this.templateService = templateService;
        this.sectionRepository = sectionRepository;
    }

    /**
     * 根据用户级别过滤可见Section
     *
     * @param templateId 模板ID
     * @param userLevel 用户付费级别 (1=BASIC, 2=STANDARD, 3=PROFESSIONAL, 4=VIP)
     * @return 可见的Section列表（按renderOrder排序）
     */
    public List<TemplateSection> filterSectionsByLevel(Long templateId, int userLevel) {
        List<TemplateSection> allSections = sectionRepository.findByTemplateId(templateId);

        List<TemplateSection> visible = allSections.stream()
            .filter(s -> isVisible(s, userLevel))
            .sorted((a, b) -> {
                int orderA = a.getRenderOrder() != null ? a.getRenderOrder() : 0;
                int orderB = b.getRenderOrder() != null ? b.getRenderOrder() : 0;
                return Integer.compare(orderA, orderB);
            })
            .toList();

        int filtered = allSections.size() - visible.size();
        log.debug("[MultiLevelRenderer] templateId={}, userLevel={}, 全部{}节→可见{}节(过滤{}节)",
            templateId, userLevel, allSections.size(), visible.size(), filtered);

        return visible;
    }

    /**
     * 判断Section对指定级别是否可见
     *
     * 规则: section.minLevel <= userLevel 时可见
     *   - VIP(4) 看到所有 minLevel ≤ 4 的 Section
     *   - BASIC(1) 只能看到 minLevel = 1 的 Section
     */
    public boolean isVisible(TemplateSection section, int userLevel) {
        if (section == null) return false;

        int minLevel = section.getMinLevel() != null ? section.getMinLevel() : 1;

        // 核心规则: minLevel <= userLevel 时可见
        boolean visible = minLevel <= userLevel;

        if (!visible) {
            log.debug("[MultiLevelRenderer] 过滤Section: {} (minLevel={} > userLevel={})",
                section.getSectionCode(), minLevel, userLevel);
        }

        return visible;
    }

    /**
     * 计算当前级别可见的AI占比
     */
    public double calculateAiPercentage(Long templateId, int userLevel) {
        List<TemplateSection> sections = filterSectionsByLevel(templateId, userLevel);

        double totalWeight = sections.stream()
            .filter(s -> s.getAiWeight() != null)
            .mapToDouble(TemplateSection::getAiWeight)
            .sum();

        long aiCount = sections.stream().filter(TemplateSection::isAiGenerated).count();
        long totalCount = sections.size();

        double percentage = totalCount > 0 ? (double) aiCount / totalCount * 100 : 0;

        log.debug("[MultiLevelRenderer] userLevel={}, AI占比={}%, AI权重合计={}",
            userLevel, String.format("%.1f", percentage), totalWeight);

        return percentage;
    }

    /**
     * 获取级别名称
     */
    public static String getLevelName(int level) {
        return ReportLevel.fromLevel(level).getName();
    }

    /**
     * 获取级别描述
     */
    public static String getLevelDescription(int level) {
        return ReportLevel.fromLevel(level).getDescription();
    }

    /**
     * 获取指定级别的AI内容最大字数限制
     */
    public static int getAiMaxChars(int level) {
        return ReportLevel.fromLevel(level).getAiMaxChars();
    }
}
