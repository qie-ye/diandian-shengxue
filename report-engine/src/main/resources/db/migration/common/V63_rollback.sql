-- V63 回滚: 清空九科画像种子数据（t_xqzd_tier_portrait）
DELETE FROM t_xqzd_tier_portrait
WHERE subject_code IN ('yw','sx','yy','wl','hx','sw','zz','ls','dl');