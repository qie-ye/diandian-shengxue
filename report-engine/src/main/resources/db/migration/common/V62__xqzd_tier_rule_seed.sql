-- V62: 学情诊断分段规则库建表 + 规则种子（调研报告《高考九科分数段学生画像调研报告》V1.3）
-- 内容: ① t_xqzd_tier_rule 规则表：九科分段切点（2.5 总表）、五步推导链（13.1）、T1-T7 通用画像（12 章）、
--        四种偏科结构（12 章规律2）、家长沟通表述纪律（13.2）；
--       ② 画像数据另行 V63 种子（t_xqzd_tier_portrait，九科 63 段）。
-- 用途: 规则沉淀 + 后续 8084 分段就绪后按 tier 查询/装配；提示词侧已通过 V61 引用画像特征。
-- 回滚: V62_rollback.sql（DROP 两张表）

CREATE TABLE IF NOT EXISTS t_xqzd_tier_rule (
  id BIGINT NOT NULL AUTO_INCREMENT,
  rule_key VARCHAR(64) NOT NULL COMMENT '规则键',
  rule_name VARCHAR(128) NOT NULL COMMENT '规则名',
  rule_value JSON NOT NULL COMMENT '规则内容(JSON)',
  remark VARCHAR(500) DEFAULT NULL COMMENT '说明',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rule_key (rule_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学情诊断分段规则库（调研报告 V1.3）';

CREATE TABLE IF NOT EXISTS t_xqzd_tier_portrait (
  id BIGINT NOT NULL AUTO_INCREMENT,
  subject_code VARCHAR(16) NOT NULL COMMENT '科目编码: yw/sx/yy/wl/hx/sw/zz/ls/dl',
  subject_name VARCHAR(16) NOT NULL COMMENT '科目名',
  tier VARCHAR(4) NOT NULL COMMENT 'T1-T7',
  score_range VARCHAR(64) NOT NULL COMMENT '该段参考分区间',
  level_name VARCHAR(32) NOT NULL COMMENT '对应院校层(L1-L7)',
  title VARCHAR(64) NOT NULL COMMENT '画像标题',
  level_desc VARCHAR(64) DEFAULT NULL COMMENT '段位等级描述',
  quick VARCHAR(512) DEFAULT NULL COMMENT '画像速览',
  shine VARCHAR(512) DEFAULT NULL COMMENT '闪光面',
  parent VARCHAR(1024) DEFAULT NULL COMMENT '给家长的话',
  source VARCHAR(64) DEFAULT NULL COMMENT '数据来源(调研报告章节)',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_subject_tier (subject_code, tier)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学情诊断九科分段画像库（调研报告 V1.3）';

-- ===== 规则种子 =====
-- 1) 语数英（满分150，原始分）切点 2.5 总表
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('score_cut_main', '语数英分段切点(满分150)', JSON_OBJECT(
  'full', 150,
  'unit', '原始分',
  'subjects', JSON_OBJECT(
    '语文', JSON_OBJECT('T1','>=128','T2','121-127','T3','115-120','T4','109-114','T5','100-108','T6','96-99','T7','<96'),
    '数学', JSON_OBJECT('T1','>=136','T2','122-135','T3','112-121','T4','98-111','T5','82-97','T6','74-81','T7','<74'),
    '英语', JSON_OBJECT('T1','>=132','T2','122-131','T3','114-121','T4','104-113','T5','92-103','T6','86-91','T7','<86')),
  'rate_range', JSON_OBJECT('T1','85-91%','T2','81-90%','T3','75-81%','T4','65-76%','T5','55-72%','T6','49-66%','T7','<50-64%')),
 '2026 新课标卷主流难度校准示意值，正式用占比口径优先');

-- 2) 物理/历史（满分100，原始分）切点
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('score_cut_primary', '首选科目分段切点(物理/历史, 满分100)', JSON_OBJECT(
  'full', 100,
  'unit', '原始分',
  'subjects', JSON_OBJECT(
    '物理', JSON_OBJECT('T1','>=89','T2','80-88','T3','73-79','T4','63-72','T5','52-62','T6','47-51','T7','<47'),
    '历史', JSON_OBJECT('T1','>=95','T2','87-94','T3','80-86','T4','72-79','T5','62-71','T6','57-61','T7','<57')),
  'rate_range', JSON_OBJECT('T1','>=89%(历史>=95%)','T2','80-94%','T3','73-86%','T4','63-79%','T5','52-71%','T6','47-61%','T7','<47-57%')),
 '2026 校准示意值；历史全表整体上移约8分(V1.1修正)');

-- 3) 赋分四科（化学/生物/思想政治/地理，等级赋分）切点
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('score_cut_assigned', '再选赋分科目分段切点(化/生/政/地, 等级赋分)', JSON_OBJECT(
  'full', 100,
  'unit', '等级赋分',
  'subjects', JSON_OBJECT(
    '化学', JSON_OBJECT('T1','>=99','T2','96-98','T3','91-95','T4','81-90','T5','71-80','T6','65-70','T7','<65'),
    '生物', JSON_OBJECT('T1','>=99','T2','96-98','T3','91-95','T4','81-90','T5','71-80','T6','65-70','T7','<65'),
    '政治', JSON_OBJECT('T1','>=99','T2','96-98','T3','91-95','T4','81-90','T5','71-80','T6','65-70','T7','<65'),
    '地理', JSON_OBJECT('T1','>=99','T2','96-98','T3','91-95','T4','81-90','T5','71-80','T6','65-70','T7','<65')),
  'grade_ratio', 'A/B/C/D/E=15%/35%/35%/13%/2%(100-86/85-71/70-56/55-41/40-30)'),
 '赋分制政策构造，占比切点可直接换算，不随难度漂移');

-- 4) 五步推导链（13.1）
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('five_step', '五步推导链(13.1)', JSON_ARRAY(
  '校准分段: 取最近一次大型考试各科成绩，按本省当年一分一段表换算省排名占比，对照 2.5 总表确定各科分段(T1-T7)。占比优先，参考分仅辅助。',
  '读画像: 按各科分段读对应画像，家长用日常观察逐条验证(作业是否真独立、错题本是否二刷)。画像给假设，观察给证实。',
  '看结构: 七科等级分布形态，判断偏科类型(四种形态，见 bias_pattern)。',
  '定杠杆: 按各分段画像的"给家长的话"，挑确定性最高、时间成本最低的 2-3 个动作(记忆型科目优先于能力型，止血优先于拔高)。',
  '对层次: 把各科分段映射回院校层次(L1-L7)，回答"哪科够得着目标层、哪科拖后腿"，形成提分性价比排序。'),
 '生成诊断结论时的思考顺序，不必写入输出');

-- 5) T1-T7 通用画像（12章）
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('general_portrait', 'T1-T7 跨学科通用画像(12章)', JSON_ARRAY(
  JSON_OBJECT('tier','T1','title','自我驱动的完整体系者','classroom','验证式听课，超前自学','homework','独立高效，错题本记思维断点','attitude','内驱、精细、有复盘系统','lever','稳定性与临场兑现率'),
  JSON_OBJECT('tier','T2','title','勤奋严谨的跟随者','classroom','高专注，全程跟随','homework','从不拖欠，错题管理到位','attitude','自律、求稳、训练量足','lever','压轴/深水区的选择性突破'),
  JSON_OBJECT('tier','T3','title','方法缺口的执行者','classroom','听得懂、消化打折','homework','完成好但复盘浅','attitude','态度端正，停在"做题层"','lever','复盘深度+精细化(性价比最高段)'),
  JSON_OBJECT('tier','T4','title','勤奋而方法陈旧者','classroom','基础能跟、综合掉队','homework','基础做、难题搜、不复盘','attitude','"假努力"特征显现','lever','方法改造'),
  JSON_OBJECT('tier','T5','title','单点/多点塌陷者','classroom','选择性收听','homework','搜题依赖、应付成形','attitude','畏难回避循环固化','lever','断层回填+止血优先'),
  JSON_OBJECT('tier','T6','title','习得性无助者','classroom','礼貌性在场','homework','抄交为主','attitude','自我标签固化','lever','最低限度重建+现实目标'),
  JSON_OBJECT('tier','T7','title','系统性退出者','classroom','退出或纪律问题','homework','不交常态','attitude','学业系统瓦解','lever','路径重选优先于补分')),
 '画像为群体共性归纳，不是对个体的定论');

-- 6) 四种偏科结构（12章规律2）
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('bias_pattern', '四种偏科结构形态(12章规律2)', JSON_ARRAY(
  '数理高文科低=理科脑/阅读欠账型',
  '文科高数理低=避险型/抽象思维弱型',
  '主科高选科低=时间分配失衡型',
  '全科均匀中段=方法平庸型'),
 '对应完全不同的规划建议，diagnosis/priority 中体现');

-- 7) 家长沟通表述纪律（13.2）
INSERT INTO t_xqzd_tier_rule (rule_key, rule_name, rule_value, remark) VALUES
('expression_discipline', '家长沟通表述纪律(13.2)', JSON_ARRAY(
  '画像用群体口吻(这个分段的孩子通常...)，不用个体判定口吻(你的孩子就是...)',
  '每条负面特征必配可执行改变动作，只指出问题不给路径=制造焦虑',
  '提分空间表述必带条件与周期(如按XX动作执行一个学期，目标T5→T4)，不做无条件承诺',
  '涉及升学路径调整建议必须提示决策前置条件(政策核查、学校资源、孩子意愿)',
  '引用性别视角内容执行2.7纪律(群体趋势、不作个体预判)',
  '向家长呈现画像时"闪光面"不得省略'),
 '与家长沟通的表述红线');