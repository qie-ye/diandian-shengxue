-- V44: 智能体模板编排平台（ATB）— 组件域四表
-- 依据: tasks/智能体模板编排平台-V1.0-数据库设计.md §四（已拍板）
-- 结构: 主表(只承载当前发布版) / 草稿(每组件至多一行) / 版本快照(不可变) / 改动日志 —— 与 V36 提示词域同构
-- payload 整存拍板: 索引列 + payload 单 JSON（契约演进零 ALTER）
-- 回滚: V44_rollback.sql
-- 种子: V47__atb_seed_components.sql

-- 1) 组件定义主表：一个组件一行，只承载当前发布版（状态机以数据库设计 §八为准）
CREATE TABLE IF NOT EXISTS t_atb_component_definition (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    component_code  VARCHAR(64) NOT NULL COMMENT '组件编码 ^[a-z][a-z0-9_]*$',
    name            VARCHAR(100) NOT NULL COMMENT '组件中文名（编辑器组件栏）',
    category        VARCHAR(20) NOT NULL COMMENT '分类: basic/business/agent/layout',
    container       TINYINT NOT NULL DEFAULT 0 COMMENT '是否容器组件(可有children): 0否/1是',
    renderer_key    VARCHAR(50) NOT NULL DEFAULT 'freemarker' COMMENT '渲染器键: freemarker=通用片段渲染, 其他=RendererRegistry Bean名',
    status          TINYINT NOT NULL DEFAULT 0 COMMENT '0未发布/1已发布/2已下线',
    version         VARCHAR(32) NOT NULL DEFAULT 'v1.0' COMMENT '当前发布版业务版本 v{大}.{小}(仅展示,排序用版本表id)',
    payload         JSON NOT NULL COMMENT '完整定义JSON: description/icon/allowedChildren/template/propsSchema/defaultProps/dataSchema/styleSchema/sampleData',
    published_at    DATETIME COMMENT '最近发布时间',
    created_by      VARCHAR(50) COMMENT '创建人',
    created_at      DATETIME NOT NULL COMMENT '创建时间',
    updated_by      VARCHAR(50) COMMENT '最近更新人',
    updated_at      DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_atb_comp_code (component_code),
    KEY idx_atb_comp_cat_status (category, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB组件定义主表(只承载当前发布版,payload=索引列外的完整定义)';

-- 2) 组件草稿表：每组件至多一行，可覆盖（乐观锁 revision）
CREATE TABLE IF NOT EXISTS t_atb_component_definition_draft (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    component_code  VARCHAR(64) NOT NULL COMMENT '组件编码',
    payload         LONGTEXT NOT NULL COMMENT '草稿完整定义JSON(与主表payload同构,含template片段)',
    base_version    VARCHAR(32) NOT NULL COMMENT '草稿基于的发布版本',
    revision        INT NOT NULL DEFAULT 1 COMMENT '乐观锁,每次save+1(门禁失败不增)',
    updated_by      VARCHAR(50) COMMENT '最近更新人',
    updated_at      DATETIME NOT NULL COMMENT '最近更新时间',
    UNIQUE KEY uk_atb_comp_draft (component_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB组件草稿(每组件至多一行)';

-- 3) 组件版本快照表：不可变；自增 id = 内部单调序（排序/查询/归因一律用它，version 字符串仅展示）
CREATE TABLE IF NOT EXISTS t_atb_component_definition_version (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '自增id=内部单调序(排序/归因一律用它)',
    component_code  VARCHAR(64) NOT NULL COMMENT '组件编码',
    version         VARCHAR(32) NOT NULL COMMENT '业务版本 v{大}.{小}(数值递增,禁字符串比较)',
    payload         LONGTEXT NOT NULL COMMENT '该版本完整定义JSON快照(不可变)',
    smoke_status    VARCHAR(16) NOT NULL DEFAULT 'NOT_RUN' COMMENT '组件级冒烟(P2启用): NOT_RUN/RUNNING/PASS/WARN/FAIL',
    smoke_at        DATETIME COMMENT '最近冒烟完成时间',
    smoke_run_id    VARCHAR(64) COMMENT '最近冒烟任务id(仅最新run可写结果)',
    published_at    DATETIME COMMENT '发布时间',
    created_by      VARCHAR(50) COMMENT '创建人',
    created_at      DATETIME NOT NULL COMMENT '创建时间',
    UNIQUE KEY uk_atb_comp_ver (component_code, version),
    KEY idx_atb_comp_ver_code (component_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB组件版本快照(不可变)';

-- 4) 组件改动日志表：仿 t_template_change_log / t_agent_prompt_change_log
CREATE TABLE IF NOT EXISTS t_atb_component_change_log (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    component_code   VARCHAR(64) NOT NULL COMMENT '组件编码',
    operation        VARCHAR(20) NOT NULL COMMENT '操作: SAVE/PUBLISH/ROLLBACK',
    from_version     VARCHAR(32) COMMENT '变更前版本',
    to_version       VARCHAR(32) COMMENT '变更后版本',
    created_version  VARCHAR(32) COMMENT '本次新建版本(rollback时为新版本号)',
    reason           VARCHAR(32) COMMENT '原因: SMOKE_FAIL/MANUAL/COMPAT_FAIL(可空)',
    old_value        LONGTEXT COMMENT '旧payload',
    new_value        LONGTEXT COMMENT '新payload',
    operator_id      BIGINT COMMENT '操作人ID',
    operator_name    VARCHAR(50) COMMENT '操作人用户名',
    changed_at       DATETIME NOT NULL COMMENT '变更时间',
    INDEX idx_atb_comp_log_code (component_code),
    INDEX idx_atb_comp_log_time (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='ATB组件改动日志';
