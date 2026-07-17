package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.TemplateSection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 模板章节数据访问层
 */
@Repository
public interface SectionRepository extends JpaRepository<TemplateSection, Long> {

    /**
     * 按模板ID查询所有章节
     */
    List<TemplateSection> findByTemplateId(Long templateId);

    /**
     * 按模板ID删除所有章节
     */
    void deleteByTemplateId(Long templateId);

    /**
     * 按模板ID计数
     */
    long countByTemplateId(Long templateId);
}
