package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbComponentDefinitionDraft;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * ATB 组件草稿仓库。
 */
public interface AtbComponentDefinitionDraftRepository extends JpaRepository<AtbComponentDefinitionDraft, Long> {

    Optional<AtbComponentDefinitionDraft> findByComponentCode(String componentCode);

    void deleteByComponentCode(String componentCode);
}
