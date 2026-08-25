-- V52 回滚：删除 V52 新增的 D1 智能体
DELETE FROM t_agent_prompt_version WHERE agent_code = 'xqzd_d1_report';
DELETE FROM t_agent_prompt WHERE agent_code = 'xqzd_d1_report';