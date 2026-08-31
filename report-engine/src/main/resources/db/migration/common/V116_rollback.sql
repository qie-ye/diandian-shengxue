-- V116 回滚：zy_employment 提示词 v1.1 → v1.0（撤销薪酬培养层次区间约束）
-- 说明: 撤销两处 REPLACE，恢复原文；版本表/change_log 删除 v1.1 记录；版本号回落 v1.0

-- 1) 铁律第 5 条移除
UPDATE t_agent_prompt
SET content = REPLACE(content,
'4. 严禁在JSON外输出markdown标记或解释文字
5. 薪酬估算值必须符合国内毕业生真实水平：本科应届起薪年薪不高于 12 万，专科/高职应届起薪年薪不高于 8 万；院校所在城市仅作区间内微调依据，不得据此突破上限',
'4. 严禁在JSON外输出markdown标记或解释文字'),
  version = '1.0',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_employment'
  AND content LIKE '%薪酬估算值必须符合国内毕业生真实水平%';

-- 2) avgSalary 估算规则回退为本科口径原文
UPDATE t_agent_prompt
SET content = REPLACE(content,
'- avgSalary: 应届起薪年薪（元，整数）。数据中已有的原样保留；缺失的按培养层次估算：本科专业参考 60000-120000，专科/高职专业参考 40000-80000，严禁超出所属层次区间',
'- avgSalary: 应届起薪年薪（元，整数）。数据中已有的原样保留；缺失的按专业市场水平估算（如 96000）'),
  version = '1.0',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'zy_employment'
  AND content LIKE '%按培养层次估算%';

-- 3) 删除 v1.1 版本快照
DELETE FROM t_agent_prompt_version
WHERE agent_code = 'zy_employment' AND version = '1.1';

-- 4) 删除 v1.1 改动日志
DELETE FROM t_agent_prompt_change_log
WHERE agent_code = 'zy_employment' AND to_version = '1.1' AND reason = 'ZY_EMPLOYMENT_SALARY_RANGE';
