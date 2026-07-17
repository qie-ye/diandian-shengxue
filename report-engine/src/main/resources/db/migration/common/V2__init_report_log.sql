-- V2: 初始化报告生成日志表
CREATE TABLE IF NOT EXISTS t_report_generation_log (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    template_id         BIGINT NOT NULL COMMENT '模板ID',
    template_version    VARCHAR(20) NOT NULL COMMENT '模板版本号',
    user_id             BIGINT NOT NULL COMMENT '用户ID',
    student_id          BIGINT COMMENT '学生ID',
    report_type         VARCHAR(50) COMMENT '报告类型',
    generation_time     INT COMMENT '生成耗时(秒)',
    file_size           INT COMMENT 'PDF大小(KB)',
    file_url            VARCHAR(500) COMMENT 'PDF存储URL(MinIO)',
    status              TINYINT DEFAULT 0 COMMENT '0生成中/1成功/2失败',
    error_msg           VARCHAR(500) COMMENT '错误信息',
    user_rating         TINYINT COMMENT '用户评分1-5',
    -- AI可信链路追踪
    ai_format_check     TINYINT DEFAULT 0 COMMENT '0未校验/1通过/2失败',
    ai_fact_check       TINYINT DEFAULT 0 COMMENT '0未校验/1通过/2失败已修正/3失败降级',
    ai_token_used       INT DEFAULT 0 COMMENT 'Token消耗数',
    ai_retry_count      TINYINT DEFAULT 0 COMMENT 'AI重试次数',
    -- AgentScope追踪(对齐AgentScope方案)
    agent_session_id    VARCHAR(100) COMMENT 'AgentScope会话ID',
    agent_tool_calls    INT DEFAULT 0 COMMENT 'Agent工具调用次数',
    agent_iterations    INT DEFAULT 0 COMMENT 'Agent推理迭代次数',
    agent_model_used    VARCHAR(50) COMMENT '使用的模型名称',
    fallback_triggered  TINYINT DEFAULT 0 COMMENT '是否触发降级: 0否/1是',
    fallback_reason     VARCHAR(256) COMMENT '降级原因',
    -- 生成阶段快照JSON
    phase_snapshot      JSON COMMENT '各阶段状态快照',
    created_at          DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at        DATETIME COMMENT '完成时间',
    INDEX idx_user (user_id),
    INDEX idx_template (template_id),
    INDEX idx_status_created (status, created_at),
    INDEX idx_ai_token (template_id, ai_token_used) COMMENT '运营看板按模板查Token消耗'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报告生成日志表';

-- V2: 商业化埋点事件表
CREATE TABLE IF NOT EXISTS t_biz_event (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    event_type          VARCHAR(50) NOT NULL COMMENT '事件类型: generate/success/fail/purchase/rate',
    user_id             BIGINT NOT NULL COMMENT '用户ID',
    template_id         BIGINT COMMENT '模板ID',
    template_code       VARCHAR(50) COMMENT '模板代码',
    report_level        VARCHAR(20) COMMENT '报告级别: BASIC/STANDARD/PROFESSIONAL/VIP',
    energy_cost         INT DEFAULT 0 COMMENT '消耗能量豆',
    event_data          JSON COMMENT '事件详情',
    event_time          DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '事件发生时间',
    INDEX idx_event_type (event_type),
    INDEX idx_user_time (user_id, event_time),
    INDEX idx_event_time (event_time) COMMENT '预留按月分区'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商业化埋点事件表';
