package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbTemplateDraft;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * ATB 模板草稿仓库。
 */
public interface AtbTemplateDraftRepository extends JpaRepository<AtbTemplateDraft, Long> {

    Optional<AtbTemplateDraft> findByTemplateId(Long templateId);

    void deleteByTemplateId(Long templateId);
}
