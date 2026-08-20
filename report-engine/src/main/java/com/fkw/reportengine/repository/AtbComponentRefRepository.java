package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbComponentRef;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * ATB 引用派生表仓库。
 */
public interface AtbComponentRefRepository extends JpaRepository<AtbComponentRef, Long> {

    /** 草稿引用行（version_id IS NULL）——save 时先删后插 */
    void deleteByTemplateIdAndTemplateVersionIdIsNull(Long templateId);

    /** 全量删除（publish/rollback 重建版本行时用） */
    void deleteByTemplateId(Long templateId);

    List<AtbComponentRef> findByTemplateId(Long templateId);

    /** 组件影响半径：引用该组件的模板 id 去重清单（含草稿引用与版本引用） */
    @Query("SELECT DISTINCT r.templateId FROM AtbComponentRef r WHERE r.componentCode = :componentCode")
    List<Long> findTemplateIdsByComponentCode(@Param("componentCode") String componentCode);

    /** Agent 引用查询：引用该 agent 的模板 id 去重清单 */
    @Query("SELECT DISTINCT r.templateId FROM AtbComponentRef r WHERE r.agentCode = :agentCode")
    List<Long> findTemplateIdsByAgentCode(@Param("agentCode") String agentCode);

    /** Agent 被引用模板计数（Agent 发现接口 referencedByTemplates） */
    long countDistinctTemplateIdByAgentCode(String agentCode);

    /** 组件被引用模板计数（影响半径接口） */
    long countDistinctTemplateIdByComponentCode(String componentCode);
}
