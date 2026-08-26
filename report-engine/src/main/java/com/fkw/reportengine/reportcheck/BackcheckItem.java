package com.fkw.reportengine.reportcheck;

/**
 * 数字回检结果项（轨2-4 数字回检最小试点，拍板 Q4）。
 *
 * <p>每个被回检的数字输出：字段 / 数据源 / 口径 / 报告值 / 演算值 / 状态 / 说明。
 * 状态三态：
 * <ul>
 *   <li>PASS — 报告值可由数据源精确演算且一致（如校内百分位 = 校排/总数）</li>
 *   <li>DEVIATION — 报告值与演算值偏差超容差</li>
 *   <li>ESTIMATE_UNVERIFIED — AI 预估（估算）数字，无精确数据源，须声明口径与置信区间</li>
 * </ul>
 */
public record BackcheckItem(
        String field,
        String dataSource,
        String rule,
        String reported,
        String computed,
        Status status,
        String note
) {

    public enum Status { PASS, DEVIATION, ESTIMATE_UNVERIFIED }

    public static BackcheckItem pass(String field, String dataSource, String rule,
                                     String reported, String computed, String note) {
        return new BackcheckItem(field, dataSource, rule, reported, computed, Status.PASS, note);
    }

    public static BackcheckItem deviation(String field, String dataSource, String rule,
                                          String reported, String computed, String note) {
        return new BackcheckItem(field, dataSource, rule, reported, computed, Status.DEVIATION, note);
    }

    public static BackcheckItem estimate(String field, String dataSource, String rule,
                                         String reported, String note) {
        return new BackcheckItem(field, dataSource, rule, reported, null, Status.ESTIMATE_UNVERIFIED, note);
    }
}
