package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ExpertPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 专家包仓库（V123 表）。
 */
public interface ExpertPackageRepository extends JpaRepository<ExpertPackage, Long> {

    /** 按角色查专家包（AG-01~AG-05） */
    Optional<ExpertPackage> findByRole(String role);
}
