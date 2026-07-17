package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ReportTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 模板数据访问层
 */
@Repository
public interface TemplateRepository extends JpaRepository<ReportTemplate, Long> {

    /**
     * 按模板代码查询
     */
    Optional<ReportTemplate> findByTemplateCode(String templateCode);

    /**
     * 检查模板代码是否存在
     */
    boolean existsByTemplateCode(String templateCode);

    /**
     * 按分类和状态分页查询
     */
    Page<ReportTemplate> findByCategoryAndStatus(String category, Integer status, Pageable pageable);

    /**
     * 按分类分页查询
     */
    Page<ReportTemplate> findByCategory(String category, Pageable pageable);

    /**
     * 按状态分页查询
     */
    Page<ReportTemplate> findByStatus(Integer status, Pageable pageable);

    /**
     * 更新灰度比例
     */
    @Modifying
    @Query("UPDATE ReportTemplate t SET t.versionGrayPercent = :versionGray, t.agentGrayPercent = :agentGray, t.updatedAt = CURRENT_TIMESTAMP WHERE t.id = :id")
    int updateGrayPercent(@Param("id") Long id, @Param("versionGray") Integer versionGray, @Param("agentGray") Integer agentGray);

    /**
     * 更新状态
     */
    @Modifying
    @Query("UPDATE ReportTemplate t SET t.status = :status, t.updatedAt = CURRENT_TIMESTAMP WHERE t.id = :id")
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);
}
