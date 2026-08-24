package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbTemplateChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * ATB 模板改动日志仓库。
 */
public interface AtbTemplateChangeLogRepository extends JpaRepository<AtbTemplateChangeLog, Long> {

    List<AtbTemplateChangeLog> findByTemplateIdOrderByChangedAtDesc(Long templateId);

    void deleteByTemplateId(Long templateId);
}
