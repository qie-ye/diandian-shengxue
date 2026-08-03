package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.TemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 模板版本快照数据访问层
 *
 * 对应表: t_template_version
 * 提供按模板ID或模板编码查询历史版本的能力（按快照时间倒序）。
 */
@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, Long> {

    /**
     * 按模板ID查询所有版本快照（按时间倒序）
     *
     * @param templateId 模板ID
     * @return 该模板的版本快照列表
     */
    List<TemplateVersion> findByTemplateIdOrderBySnapshotAtDesc(Long templateId);

    /**
     * 按模板编码查询所有版本快照（按时间倒序）
     *
     * @param templateCode 模板编码
     * @return 该模板的版本快照列表
     */
    List<TemplateVersion> findByTemplateCodeOrderBySnapshotAtDesc(String templateCode);
}
