package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbTemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * ATB 模板版本快照仓库。
 */
public interface AtbTemplateVersionRepository extends JpaRepository<AtbTemplateVersion, Long> {

    List<AtbTemplateVersion> findByTemplateIdOrderByIdDesc(Long templateId);

    Optional<AtbTemplateVersion> findByTemplateIdAndVersion(Long templateId, String version);

    void deleteByTemplateId(Long templateId);

    /** 最近 smoke_status ∈ {PASS, WARN} 的版本（按自增 id 倒序，跳过 FAIL/NOT_RUN/RUNNING）——一键回滚目标 */
    default Optional<AtbTemplateVersion> findLatestVerified(Long templateId) {
        return findByTemplateIdOrderByIdDesc(templateId).stream()
                .filter(v -> "PASS".equals(v.getSmokeStatus()) || "WARN".equals(v.getSmokeStatus()))
                .findFirst();
    }
}
