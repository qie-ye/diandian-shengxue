package com.fkw.reportengine.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * 生成时间仪式感配置（运营可动态调整）
 *
 * <p>既是 application.yml（{@code diandian.report.generation-time.*}）的绑定载体，
 * 也是 Redis 运行时配置（{@code report:config:generation-time}）的载体。
 * <p>内部统一按秒存储/计算（minutes×60），运营界面按分钟填写。
 * <p>参考时长来源：{@code MANUAL}（人工，本期唯一生效）/{@code AUTO}（真实统计，M2b 后启用）。
 * <p>每份报告可单独覆盖：{@code templates.{templateCode}.{level}.overrideMinutes}（1~1440，无 0 语义）。
 */
@Data
public class GenTimeConfig {

    /** 总开关：false=完即见（不等待），仍返回参考时长供前端展示 */
    private boolean enabled = true;

    /** 参考时长来源：MANUAL(人工) / AUTO(真实统计，M2b 后启用) */
    private String sourceMode = "MANUAL";

    /** 兜底默认分钟（未人工/未统计时），1~1440 */
    @Min(1)
    @Max(1440)
    private int defaultMinutes = 5;

    /** 统计窗口(天)，M2b 用 */
    @Min(1)
    @Max(90)
    private int statsWindowDays = 7;

    /** 统计下界过滤(秒)，M2b 用 */
    @Min(1)
    @Max(600)
    private int statsMinSeconds = 3;

    /** 统计上界过滤(秒)，M2b 用 */
    @Min(1)
    @Max(3600)
    private int statsMaxSeconds = 120;

    /** 最小样本数，M2b 用 */
    @Min(1)
    @Max(1000)
    private int minSamples = 5;

    /** 审核总开关：true=生成完成后进入待运营审核（超时自动放行），false=完即见 */
    private boolean reviewEnabled = false;

    /** 审核等待分钟（生成完成后的等待窗口，超时未放行自动展示），1~1440 */
    @Min(1)
    @Max(1440)
    private int reviewMinutes = 30;

    /** 每 (template_code, level) 的单独覆盖 */
    private Map<String, Map<String, TemplateOverride>> templates = new HashMap<>();

    /**
     * 获取某报告生效的人工覆盖秒数（无覆盖返回 null）
     */
    public Integer getOverrideSeconds(String templateCode, Integer level) {
        if (templateCode == null || level == null) return null;
        Map<String, TemplateOverride> byLevel = templates.get(templateCode);
        if (byLevel == null) return null;
        TemplateOverride ov = byLevel.get(String.valueOf(level));
        if (ov == null || ov.getOverrideMinutes() == null) return null;
        return ov.getOverrideMinutes() * 60;
    }

    /**
     * 获取某报告生效的审核等待覆盖秒数（无覆盖返回 null）
     */
    public Integer getReviewOverrideSeconds(String templateCode, Integer level) {
        if (templateCode == null || level == null) return null;
        Map<String, TemplateOverride> byLevel = templates.get(templateCode);
        if (byLevel == null) return null;
        TemplateOverride ov = byLevel.get(String.valueOf(level));
        if (ov == null || ov.getReviewOverrideMinutes() == null) return null;
        return ov.getReviewOverrideMinutes() * 60;
    }

    @Data
    public static class TemplateOverride {
        /** 人工覆盖分钟（必须 >0，无 0 语义），1~1440 */
        @Min(1)
        @Max(1440)
        private Integer overrideMinutes;

        /** 审核等待覆盖分钟（必须 >0，无 0 语义），1~1440 */
        @Min(1)
        @Max(1440)
        private Integer reviewOverrideMinutes;
    }
}
