-- V32: Agent 执行质量埋点表
-- 记录每个 Agent 的执行耗时/状态/token/输出长度/prompt版本，供成本归因与质量监控。
-- 不含学生明细（姓名/学校/成绩），只落 taskId 与指标。
-- 回滚: DROP TABLE agent_execution_log;

CREATE TABLE IF NOT EXISTS agent_execution_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id VARCHAR(64) NOT NULL COMMENT '生成任务ID',
  template_code VARCHAR(64) NOT NULL COMMENT '模板code',
  agent_code VARCHAR(64) NOT NULL COMMENT 'Agent code',
  prompt_version INT DEFAULT 1 COMMENT 'prompt版本表本轮不建,先记常量',
  model VARCHAR(64) NULL COMMENT '模型标识',
  status VARCHAR(16) NOT NULL COMMENT 'OK/DEGRADED/TIMEOUT/ERROR/EMPTY',
  latency_ms INT NULL COMMENT '耗时ms',
  tokens_in INT NULL COMMENT '输入token',
  tokens_out INT NULL COMMENT '输出token',
  output_length INT NULL COMMENT '输出内容长度',
  fallback_type VARCHAR(16) NULL COMMENT 'fallback类型 MARKER/EMPTY/FAIL',
  error_msg VARCHAR(512) NULL COMMENT '失败/降级原因',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_task (task_id),
  KEY idx_agent_ver (agent_code, prompt_version, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent执行质量埋点';
