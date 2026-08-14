-- V36: 提示词版本管理四表
-- 背景：提示词原为 Java Catalog 常量（25 个 agent），本版本引入 DB 存储 + 版本管理。
-- 结构：主表(只承载当前发布版) / 版本快照(不可变) / 草稿(每 agent 至多一行) / 改动日志
-- 回滚: V36_rollback.sql
-- 种子: V37__seed_agent_prompt.sql

-- 1) 提示词主表：一个 agent 一行，只承载当前发布版（状态机以设计 §四为准）
CREATE TABLE IF NOT EXISTS t_agent_prompt (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_code VARCHAR(64) NOT NULL COMMENT 'Agent 编码（如 sxpg_positioning）',
    module VARCHAR(32) NOT NULL COMMENT '模块: 升学评估/多元升学/选科沙盘/学情诊断',
    agent_name VARCHAR(100) COMMENT '展示名',
    description VARCHAR(500) COMMENT '用途说明',
    content LONGTEXT NOT NULL COMMENT '当前发布版正文（不含全局约束，约束独立存 Redis）',
    version VARCHAR(32) NOT NULL DEFAULT 'v1.0' COMMENT '展示用业务版本（v{大}.{小} 数值递增）',
    published_at DATETIME COMMENT '当前版本发布时间',
    created_by VARCHAR(50) COMMENT '创建人',
    created_at DATETIME NOT NULL COMMENT '创建时间',
    updated_by VARCHAR(50) COMMENT '最近更新人',
    updated_at DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_prompt_code (agent_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词主表(只承载当前发布版)';

-- 2) 版本快照表：不可变；自增 id = 内部单调序（排序/查询/归因一律用它，version 字符串仅展示）
CREATE TABLE IF NOT EXISTS t_agent_prompt_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_code VARCHAR(64) NOT NULL COMMENT 'Agent 编码',
    version VARCHAR(32) NOT NULL COMMENT '业务版本号 v{大}.{小}（数值递增，禁字符串比较）',
    content LONGTEXT NOT NULL COMMENT '该版本正文（不含全局约束）',
    smoke_status VARCHAR(16) NOT NULL DEFAULT 'NOT_RUN' COMMENT '冒烟状态: NOT_RUN/RUNNING/PASS/WARN/FAIL',
    smoke_at DATETIME COMMENT '最近一次冒烟完成时间',
    smoke_run_id VARCHAR(64) COMMENT '最近一次冒烟任务 id（仅最新 run 可写结果）',
    published_at DATETIME COMMENT '发布时间',
    created_by VARCHAR(50) COMMENT '创建人',
    created_at DATETIME NOT NULL COMMENT '创建时间',
    UNIQUE KEY uk_prompt_ver (agent_code, version),
    KEY idx_prompt_ver_agent (agent_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词版本快照(不可变)';

-- 3) 草稿表：每 agent 至多一行，可覆盖（乐观锁 revision）
CREATE TABLE IF NOT EXISTS t_agent_prompt_draft (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_code VARCHAR(64) NOT NULL COMMENT 'Agent 编码',
    content LONGTEXT NOT NULL COMMENT '草稿正文',
    base_version VARCHAR(32) NOT NULL COMMENT '草稿基于的发布版本',
    revision INT NOT NULL DEFAULT 1 COMMENT '乐观锁，每次 save +1（门禁失败不增）',
    updated_by VARCHAR(50) COMMENT '最近更新人',
    updated_at DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_draft_code (agent_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词草稿(每 agent 至多一行)';

-- 4) 改动日志表：仿 t_template_change_log
CREATE TABLE IF NOT EXISTS t_agent_prompt_change_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_code VARCHAR(64) NOT NULL COMMENT 'Agent 编码',
    operation VARCHAR(20) NOT NULL COMMENT '操作: SAVE/PUBLISH/ROLLBACK',
    from_version VARCHAR(32) COMMENT '变更前版本',
    to_version VARCHAR(32) COMMENT '变更后版本',
    created_version VARCHAR(32) COMMENT '本次新建的版本（rollback 时为新版本号）',
    reason VARCHAR(32) COMMENT '原因: SMOKE_FAIL/MANUAL（PUBLISH/SAVE 可空）',
    old_value LONGTEXT COMMENT '旧值',
    new_value LONGTEXT COMMENT '新值',
    operator_id BIGINT COMMENT '操作人ID',
    operator_name VARCHAR(50) COMMENT '操作人用户名',
    changed_at DATETIME NOT NULL COMMENT '变更时间',
    INDEX idx_prompt_code (agent_code),
    INDEX idx_prompt_changed_at (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='提示词改动日志';
