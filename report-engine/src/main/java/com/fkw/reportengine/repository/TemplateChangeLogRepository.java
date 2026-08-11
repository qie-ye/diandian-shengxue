package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.TemplateChangeLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 模板改动日志 Repository
 */
public interface TemplateChangeLogRepository extends JpaRepository<TemplateChangeLog, Long> {

    /**
     * 按模板 ID 查询变更日志（时间倒序）
     */
    List<TemplateChangeLog> findByTemplateIdOrderByChangedAtDesc(Long templateId);

    /**
     * 按模板 ID 分页查询变更日志
     */
    Page<TemplateChangeLog> findByTemplateIdOrderByChangedAtDesc(Long templateId, Pageable pageable);

    /**
     * 按模板编码查询变更日志（时间倒序）
     */
    List<TemplateChangeLog> findByTemplateCodeOrderByChangedAtDesc(String templateCode);
}
