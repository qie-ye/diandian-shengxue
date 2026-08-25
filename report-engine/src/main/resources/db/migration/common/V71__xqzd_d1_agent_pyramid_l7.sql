-- V71: xqzd_d1_report 提示词 v5 — 院校金字塔由 5 层（L5-7 合并）改为完整 7 层 L1-L7
-- 背景: 用户要求金字塔完整拆开显示 7 层（示例 mock.js 中 L5-7 为合并一行，需拆开）；
--       调研报告 2.5 节院校七级分层口径: L1 顶尖名校(前1%以内)/L2 一流大学(前1-4%)/L3 双一流(前4-10%)/
--       L4 省属重点(前10-24%)/L5 公办本科(前24-50%)/L6 本科(前50-63%)/L7 高职专科(约前63%以后)。
-- 实现: 将 V52 输出格式中 pyramid 的 5 层 JSON 替换为 7 层完整 JSON；mark 含义不变。
-- 幂等: 基于 v4 content 精确 REPLACE；重复执行不破坏。
-- 回滚: V71_rollback.sql（从 t_agent_prompt_version v4 恢复 + 删除 v5）

-- 1) 主表升级 v5
UPDATE t_agent_prompt
SET content = REPLACE(content,
  '"pyramid": [
    {"level": "L1", "name": "顶尖名校层", "schools": "清北复交浙南科", "job": "选调/大厂/投行/科研", "mark": ""},
    {"level": "L2", "name": "一流大学层", "schools": "985 主流+211 头部", "job": "国企/大厂/选调/读研", "mark": "target"},
    {"level": "L3", "name": "双一流层", "schools": "211 主流+一本优质", "job": "国企/教师/公务员/读研", "mark": "current"},
    {"level": "L4", "name": "本科优质层", "schools": "一本中段+二本头部", "job": "教师/基层公务/中小企业", "mark": "safe"},
    {"level": "L5", "name": "本科基础层", "schools": "二本中段", "job": "基层岗位/技术工人", "mark": ""}
  ]',
  '"pyramid": [
    {"level": "L1", "name": "顶尖名校层", "schools": "清北、华五及同层次", "job": "头部企业、顶尖保研/选调的直通车", "mark": ""},
    {"level": "L2", "name": "一流大学层", "schools": "中坚985、头部211", "job": "大厂、央企、选调生的主流门槛", "mark": "target"},
    {"level": "L3", "name": "双一流层", "schools": "211、双一流学科建设高校", "job": "优质企业敲门砖，考研有底", "mark": "current"},
    {"level": "L4", "name": "省属重点层", "schools": "省属重点、省部共建高校", "job": "区域就业认可度高", "mark": "safe"},
    {"level": "L5", "name": "公办本科层", "schools": "公办普通本科", "job": "专业与城市决定出路", "mark": ""},
    {"level": "L6", "name": "本科层", "schools": "本科院校中后段", "job": "专业对口就业为主", "mark": ""},
    {"level": "L7", "name": "高职专科层", "schools": "高职专科院校", "job": "技能型就业与升学通道", "mark": ""}
  ]'),
  version = '5',
  updated_at = NOW(),
  updated_by = 'system'
WHERE agent_code = 'xqzd_d1_report'
  AND content LIKE '%"L5", "name": "本科基础层"%';

-- 2) 版本表新增 v5
INSERT INTO t_agent_prompt_version (agent_code, version, content, smoke_status, published_at, created_by, created_at)
SELECT agent_code, '5', content, 'NOT_RUN', NOW(), 'system', NOW()
FROM t_agent_prompt
WHERE agent_code = 'xqzd_d1_report';