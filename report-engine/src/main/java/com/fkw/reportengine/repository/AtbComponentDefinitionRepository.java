package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbComponentDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * ATB 组件定义主表仓库。
 */
public interface AtbComponentDefinitionRepository extends JpaRepository<AtbComponentDefinition, Long> {

    Optional<AtbComponentDefinition> findByComponentCode(String componentCode);

    List<AtbComponentDefinition> findByStatusOrderByIdAsc(Integer status);

    List<AtbComponentDefinition> findByCategoryAndStatusOrderByIdAsc(String category, Integer status);

    List<AtbComponentDefinition> findAllByOrderByIdAsc();

    boolean existsByComponentCode(String componentCode);
}
