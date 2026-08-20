package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * ATB 模板主表仓库。
 */
public interface AtbTemplateRepository extends JpaRepository<AtbTemplate, Long> {

    Optional<AtbTemplate> findByTemplateCode(String templateCode);

    boolean existsByTemplateCode(String templateCode);

    Page<AtbTemplate> findByCategoryAndStatus(String category, Integer status, Pageable pageable);

    Page<AtbTemplate> findByStatus(Integer status, Pageable pageable);

    Page<AtbTemplate> findByCategory(String category, Pageable pageable);
}
