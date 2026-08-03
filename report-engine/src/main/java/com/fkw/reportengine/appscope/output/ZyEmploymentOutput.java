package com.fkw.reportengine.appscope.output;

import java.util.List;

/**
 * Agent 2（就业市场分析）输出结构。
 *
 * majorJobs / majorIndustries 由 AI 基于专业名称和已有 careers/salary 数据生成，
 * 注入 recommendMajors.majors[].jobs / industries 供卡片9/卡片8渲染。
 * employmentFallback 在数据服务未提供 employmentRate 时由 AI 估算兜底。
 * 标注 aiGenerated 标识，后续接入真实数据后可替换。
 */
public record ZyEmploymentOutput(
        String majorEmploymentAnalysis,
        EmploymentTrend employmentTrend,
        List<MajorJobs> majorJobs,
        List<MajorIndustries> majorIndustries,
        List<EmploymentFallback> employmentFallback
) {
    public record EmploymentTrend(
            String overallTrend
    ) {}

    public record MajorJobs(
            String majorName,
            List<JobDetail> jobs
    ) {}

    public record JobDetail(
            String name,
            String badge,
            String salary,
            String demand,
            String desc,
            List<String> tags
    ) {}

    public record MajorIndustries(
            String majorName,
            List<IndustryItem> industries
    ) {}

    public record IndustryItem(
            String name,
            int pct
    ) {}

    /** 就业率/薪资缺失兜底 — 仅当数据服务未提供时由 AI 估算（薪资为年薪，单位元） */
    public record EmploymentFallback(
            String majorName,
            String employmentRate,
            String empGrowth,
            Double avgSalary,
            Double avgThreeSalary,
            Double avgFiveSalary
    ) {}
}
