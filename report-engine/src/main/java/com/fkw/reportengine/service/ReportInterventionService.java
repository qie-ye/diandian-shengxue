package com.fkw.reportengine.service;

import com.fkw.reportengine.entity.ReportIntervention;
import com.fkw.reportengine.repository.ReportInterventionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 报告内容兜底失败人工干预站内信服务。
 *
 * <p>生成兜底重试用尽后内容仍缺失/降级 → 落一条 PENDING 站内信，运营管理端查看/处理。
 * 落库失败不阻断生成主流程（fire-and-forget）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportInterventionService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RESOLVED = "RESOLVED";

    private final ReportInterventionRepository repository;

    /**
     * 内容兜底失败 → 落站内信（异步，非致命）。
     *
     * @param taskId        生成任务ID
     * @param templateCode  模板编码
     * @param studentId     学生ID
     * @param userId        账号用户ID
     * @param degradedSections 缺失/降级板块（outputKey 或 meta.xxx）
     * @param reason        原因摘要
     */
    @Async("generateExecutor")
    public void notifyDegraded(String taskId, String templateCode, Long studentId, Long userId,
                               List<String> degradedSections, String reason) {
        try {
            ReportIntervention r = new ReportIntervention();
            r.setTaskId(taskId);
            r.setTemplateCode(templateCode);
            r.setStudentId(studentId != null ? studentId : 0L);
            r.setUserId(userId != null ? userId : 0L);
            r.setDegradedSections(degradedSections != null ? String.join(",", degradedSections) : null);
            r.setReason(reason);
            r.setStatus(STATUS_PENDING);
            repository.save(r);
            log.warn("[ReportIntervention] 内容兜底失败已落站内信: taskId={}, template={}, degraded={}",
                    taskId, templateCode, degradedSections);
        } catch (Exception e) {
            log.warn("[ReportIntervention] 站内信落库失败(非致命): taskId={}, error={}", taskId, e.getMessage());
        }
    }

    /** 管理端列表：按状态过滤（null=全部），PENDING 优先、时间倒序，数据库分页 */
    @Transactional(readOnly = true)
    public Page<ReportIntervention> list(String status, int page, int size) {
        int pageNo = Math.max(0, page);
        int pageSize = Math.max(1, Math.min(100, size));
        PageRequest pageable = PageRequest.of(pageNo, pageSize, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        if (status == null || status.isBlank()) {
            return repository.findAll(pageable);
        }
        return repository.findByStatus(status, pageable);
    }

    /** 待处理数量（管理端角标） */
    @Transactional(readOnly = true)
    public long countPending() {
        try {
            return repository.countByStatus(STATUS_PENDING);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 标记已处理 */
    @Transactional
    public boolean resolve(Long id, String operator) {
        ReportIntervention r = repository.findById(id).orElse(null);
        if (r == null) return false;
        r.setStatus(STATUS_RESOLVED);
        r.setHandledBy(operator);
        r.setHandledAt(LocalDateTime.now());
        repository.save(r);
        log.info("[ReportIntervention] 站内信已处理: id={}, operator={}", id, operator);
        return true;
    }
}
