package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.AtbComponentChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * ATB 组件改动日志仓库。
 */
public interface AtbComponentChangeLogRepository extends JpaRepository<AtbComponentChangeLog, Long> {

    List<AtbComponentChangeLog> findByComponentCodeOrderByChangedAtDesc(String componentCode);
}
