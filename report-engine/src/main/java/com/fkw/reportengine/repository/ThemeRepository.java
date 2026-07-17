package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ReportTheme;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ThemeRepository extends JpaRepository<ReportTheme, Long> {
}
