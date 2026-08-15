-- ============================================================
-- V41: 报告内容兜底失败人工干预站内信
-- 背景：报告生成兜底重试（retryTimes）用尽后内容仍缺失/降级时，
--       落一条干预站内信（t_report_intervention），运营在管理端"人工干预"视图查看/处理。
-- ============================================================
CREATE TABLE IF NOT EXISTS t_report_intervention (
  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
  task_id VARCHAR(64) NOT NULL COMMENT '生成任务ID',
  template_code VARCHAR(50) NOT NULL COMMENT '模板编码',
  student_id BIGINT NOT NULL DEFAULT 0 COMMENT '学生ID',
  user_id BIGINT NOT NULL DEFAULT 0 COMMENT '账号用户ID',
  degraded_sections TEXT NULL COMMENT '缺失/降级板块（outputKey 或 meta.xxx）',
  reason VARCHAR(500) NULL COMMENT '降级原因摘要',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RESOLVED',
  message TEXT NULL COMMENT '详情/备注',
  handled_by VARCHAR(64) NULL COMMENT '处理人',
  handled_at DATETIME NULL COMMENT '处理时间',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  KEY idx_intervention_status (status),
  KEY idx_intervention_task (task_id),
  KEY idx_intervention_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报告内容兜底失败人工干预站内信';
