package com.fkw.reportengine.repository;

import com.fkw.reportengine.entity.ReportIntervention;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 人工干预站内信数据访问层（t_report_intervention）。
 */
@Repository
public interface ReportInterventionRepository extends JpaRepository<ReportIntervention, Long> {

    /** 按状态倒序查询（PENDING 优先，同状态按时间倒序） */
    List<ReportIntervention> findByStatusOrderByCreatedAtDesc(String status);

    /** 全部倒序查询（管理端列表） */
    List<ReportIntervention> findAllByOrderByCreatedAtDesc();

    long countByStatus(String status);

    /** 分页：按状态过滤（null 由 Service 决定走 findAll） */
    Page<ReportIntervention> findByStatus(String status, Pageable pageable);

    /** 分页：全部（由 JpaRepository 继承的 findAll(Pageable) 提供） */
}
