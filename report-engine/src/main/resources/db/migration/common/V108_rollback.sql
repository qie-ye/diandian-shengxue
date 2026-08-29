-- V108 回滚：从 atb_role_backup_v108 恢复 agent_config/树内容/组件 payload/AG-02 prompt + 删除新增版本行与变更日志
-- 前提: V108 至少成功执行过一次备份（atb_role_backup_v108 有对应行）
-- 幂等: 全部按备份行存在为条件，重复执行零副作用

-- 1) 恢复 shengxue_g1 v1.2 的 agent_config 与树内容（版本快照）
UPDATE t_atb_template_version v
JOIN atb_role_backup_v108 b
  ON b.scope='VERSION' AND b.code='shengxue_g1:v1.2'
SET v.agent_config = b.old_agent_config,
    v.content = b.old_content
WHERE v.template_code='shengxue_g1' AND v.version='v1.2';

-- 1b) 恢复 t_atb_template 主表（发布态）agent_config 与树内容
UPDATE t_atb_template t
JOIN atb_role_backup_v108 b
  ON b.scope='ATB_MAIN' AND b.code='shengxue_g1'
SET t.agent_config = b.old_agent_config,
    t.content = b.old_content
WHERE t.template_code='shengxue_g1';

-- 1c) 恢复 t_report_template（生成管线 loadAgentConfig 配置源）
UPDATE t_report_template r
JOIN atb_role_backup_v108 b
  ON b.scope='REPORT_TPL' AND b.code='shengxue_G1'
SET r.agent_config = b.old_agent_config
WHERE r.template_code='shengxue_G1';

-- 2) 恢复组件定义 payload 与版本号
UPDATE t_atb_component_definition d
JOIN atb_role_backup_v108 b
  ON b.scope='COMPONENT' AND b.code=d.component_code
SET d.payload = b.old_payload,
    d.version = b.old_version,
    d.updated_by='SYSTEM', d.updated_at=NOW()
WHERE d.component_code IN ('con_01_redlight','int_02_subject_card','act_01_weekplan','com_04_action_card','com_05_next_guide');

-- 3) 恢复 AG-02 prompt 至 v1.0（从版本表取 v1.0 快照）
UPDATE t_agent_prompt p
JOIN t_agent_prompt_version pv
  ON pv.agent_code='ag_02_class_teacher' AND pv.version='v1.0'
SET p.content = pv.content,
    p.output_schema = pv.output_schema,
    p.version = 'v1.0',
    p.updated_by='SYSTEM', p.updated_at=NOW()
WHERE p.agent_code='ag_02_class_teacher'
  AND EXISTS (SELECT 1 FROM atb_role_backup_v108 b WHERE b.scope='PROMPT' AND b.code='ag_02_class_teacher');

-- 4) 删除 V108 新增的版本行与变更日志
DELETE FROM t_agent_prompt_version
WHERE agent_code='ag_02_class_teacher' AND version='v1.1';

DELETE FROM t_agent_prompt_change_log
WHERE agent_code='ag_02_class_teacher' AND reason='T5-3_ROLE_ORCHESTRATION' AND to_version='v1.1';

DELETE FROM t_atb_component_definition_version
WHERE (component_code='con_01_redlight' AND version='v1.2')
   OR (component_code IN ('int_02_subject_card','act_01_weekplan','com_04_action_card','com_05_next_guide') AND version='v1.1');

DELETE FROM t_atb_component_change_log
WHERE reason='T5-3_ROLE_ORCHESTRATION'
  AND component_code IN ('con_01_redlight','int_02_subject_card','act_01_weekplan','com_04_action_card','com_05_next_guide');

-- 5) 删除本迁移备份表（如需保留审计可注释掉本行）
DROP TABLE IF EXISTS atb_role_backup_v108;
