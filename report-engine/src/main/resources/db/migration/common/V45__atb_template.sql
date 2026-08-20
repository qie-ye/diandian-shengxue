-- V45: 智能体模板编排平台（ATB）— 模板域四表 + 引用派生表
-- 依据: tasks/智能体模板编排平台-V1.0-数据库设计.md §五（已拍板）
-- V1 无灰度拍板：发布即全量（status 仅 0未发布/1已发布/2已下线，无灰度列）
-- agent_config = 派生列（树→AgentConfigDeriver 自动派生，outputKey=agentCode，编排器直接消费）
-- t_atb_component_ref = 引用派生表（影响半径/agent 引用查询，可从 content 重建）
-- 回滚: V45_rollback.sql
-- 种子: 不预置模板行（模板经前端 #6 接口新建，初始空树）

-- 1) 编排模板主表：一个模板一行，只承载当前发布版
CREATE TABLE IF NOT EXISTS t_atb_template (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_code   VARCHAR(64) NOT NULL COMMENT '模板编码 ^[a-z][a-z0-9_]*$',
    template_name   VARCHAR(200) NOT NULL COMMENT '模板中文名',
    category        VARCHAR(50) NOT NULL COMMENT '分类: VOLUNTEER/EVALUATION/DIAGNOSIS/SUBJECT/MULTI(沿用旧域枚举)',
    description     VARCHAR(500) COMMENT '用途说明',
    status          TINYINT NOT NULL DEFAULT 0 COMMENT '0未发布/1已发布/2已下线(V1无灰度,发布即全量)',
    version         VARCHAR(32) NOT NULL DEFAULT 'v1.0' COMMENT '当前发布版业务版本(仅展示,排序用版本表id)',
    content         LONGTEXT NOT NULL COMMENT '当前发布版Component Tree JSON(page根+组件实例树);从未发布=初始空树',
    agent_config    JSON COMMENT '派生列:由树提取的AgentConfig JSON(outputKey=agentCode),编排器直接消费,前端只读',
    published_at    DATETIME COMMENT '最近发布时间',
    created_by      VARCHAR(50) COMMENT '创建人',
    created_at      DATETIME NOT NULL COMMENT '创建时间',
    updated_by      VARCHAR(50) COMMENT '最近更新人',
    updated_at      DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_atb_tpl_code (template_code),
    KEY idx_atb_tpl_cat_status (category, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB编排模板主表(只承载当前发布版)';

-- 2) 模板草稿表：每模板至多一行（乐观锁 revision）
CREATE TABLE IF NOT EXISTS t_atb_template_draft (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id     BIGINT NOT NULL COMMENT '关联t_atb_template.id',
    content         LONGTEXT NOT NULL COMMENT '草稿Component Tree JSON',
    base_version    VARCHAR(32) NOT NULL COMMENT '草稿基于的发布版本',
    revision        INT NOT NULL DEFAULT 1 COMMENT '乐观锁,每次save+1(门禁失败不增)',
    updated_by      VARCHAR(50) COMMENT '最近更新人',
    updated_at      DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_atb_tpl_draft (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB模板草稿(每模板至多一行)';

-- 3) 模板版本快照表：不可变；自增 id = 内部单调序
CREATE TABLE IF NOT EXISTS t_atb_template_version (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '自增id=内部单调序(排序/归因一律用它)',
    template_id     BIGINT NOT NULL COMMENT '关联t_atb_template.id',
    template_code   VARCHAR(64) NOT NULL COMMENT '模板编码(冗余,快照自包含)',
    version         VARCHAR(32) NOT NULL COMMENT '业务版本 v{大}.{小}(数值递增,禁字符串比较)',
    content         LONGTEXT NOT NULL COMMENT '该版本Component Tree JSON快照(不可变)',
    component_refs  JSON COMMENT '快照时组件版本清单[{componentCode,definitionVersionId,version}](审计用,运行时不消费)',
    agent_config    JSON COMMENT '该版本派生agent_config快照',
    smoke_status    VARCHAR(16) NOT NULL DEFAULT 'NOT_RUN' COMMENT '冒烟状态: NOT_RUN/RUNNING/PASS/WARN/FAIL',
    smoke_at        DATETIME COMMENT '最近冒烟完成时间',
    smoke_run_id    VARCHAR(64) COMMENT '最近冒烟任务id(仅最新run可写结果)',
    published_at    DATETIME COMMENT '发布时间',
    created_by      VARCHAR(50) COMMENT '创建人',
    created_at      DATETIME NOT NULL COMMENT '创建时间',
    UNIQUE KEY uk_atb_tpl_ver (template_id, version),
    KEY idx_atb_tpl_ver_tid (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB模板版本快照(不可变)';

-- 4) 模板改动日志表
CREATE TABLE IF NOT EXISTS t_atb_template_change_log (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id      BIGINT NOT NULL COMMENT '模板ID',
    template_code    VARCHAR(64) NOT NULL COMMENT '模板编码',
    operation        VARCHAR(20) NOT NULL COMMENT '操作: SAVE/PUBLISH/ROLLBACK/OFFLINE',
    from_version     VARCHAR(32) COMMENT '变更前版本',
    to_version       VARCHAR(32) COMMENT '变更后版本',
    created_version  VARCHAR(32) COMMENT '本次新建版本(rollback时为新版本号)',
    reason           VARCHAR(32) COMMENT '原因: SMOKE_FAIL/MANUAL/GATE_FAIL(可空)',
    old_value        LONGTEXT COMMENT '旧content',
    new_value        LONGTEXT COMMENT '新content',
    operator_id      BIGINT COMMENT '操作人ID',
    operator_name    VARCHAR(50) COMMENT '操作人用户名',
    changed_at       DATETIME NOT NULL COMMENT '变更时间',
    INDEX idx_atb_tpl_log_tid (template_id),
    INDEX idx_atb_tpl_log_time (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB模板改动日志';

-- 5) 引用派生表：树→扁平引用行（影响半径/agent 引用查询走索引，不解析 JSON）
-- 纯派生数据：save 重建 version_id IS NULL 行；publish 插入版本行；任何时刻可从 content 重建
CREATE TABLE IF NOT EXISTS t_atb_component_ref (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_id          BIGINT NOT NULL COMMENT '关联t_atb_template.id',
    template_version_id  BIGINT COMMENT '关联t_atb_template_version.id;NULL=草稿引用(保存时重建)',
    node_id              VARCHAR(16) NOT NULL COMMENT '树节点id(nanoid12)',
    component_code       VARCHAR(64) NOT NULL COMMENT '节点引用的组件编码',
    agent_code           VARCHAR(64) COMMENT 'dataSource.type=agent时的agentCode(否则NULL)',
    created_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    KEY idx_atb_ref_comp (component_code),
    KEY idx_atb_ref_agent (agent_code),
    KEY idx_atb_ref_tpl (template_id),
    KEY idx_atb_ref_ver (template_version_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB模板→组件/agent引用派生表(可从content重建,不设唯一键)';
