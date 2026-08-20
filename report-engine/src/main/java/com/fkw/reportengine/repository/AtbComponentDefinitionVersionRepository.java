package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbComponentDefinitionVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * ATB 组件版本快照仓库。
 */
public interface AtbComponentDefinitionVersionRepository extends JpaRepository<AtbComponentDefinitionVersion, Long> {

    List<AtbComponentDefinitionVersion> findByComponentCodeOrderByIdDesc(String componentCode);

    Optional<AtbComponentDefinitionVersion> findByComponentCodeAndVersion(String componentCode, String version);

    Optional<AtbComponentDefinitionVersion> findFirstByComponentCodeOrderByIdDesc(String componentCode);
}
