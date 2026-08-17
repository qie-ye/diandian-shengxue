package com.fkw.reportengine.appscope.agent;

import lombok.extern.slf4j.Slf4j;
import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination;

import java.util.Set;
import java.util.function.Predicate;

/**
 * 智能体 agentCode 自动生成工具（拍板：中文名 → 拼音 → 模块前缀_英文段）。
 *
 * <p>规则：{@code {模块前缀}_{中文名拼音}}，如「专业对比分析」在多元升学 → {@code dysx_zhuanyeduibifenxi}。
 * <ul>
 *   <li>模块前缀：升学评估=sxpg / 多元升学=dysx / 选科沙盘=xkpt / 学情诊断=xqzd；</li>
 *   <li>中文 → 全拼小写（无声调）；非字母数字 → {@code _}；连续分隔符合并；首尾去分隔符；</li>
 *   <li>截断 30 字符防止过长；</li>
 *   <li>冲突时由调用方追加序号（{@code _2}、{@code _3}…）。</li>
 * </ul>
 * 拼音转换失败（多音字/异常）时回退为中文名去除特殊字符的原文，仍不阻断创建。
 */
@Slf4j
public final class AgentCodeGenerator {

    private AgentCodeGenerator() {}

    /** 模块 → 前缀映射（配置数据，非业务分支） */
    public static final java.util.Map<String, String> MODULE_PREFIX = java.util.Map.of(
            "升学评估", "sxpg",
            "多元升学", "dysx",
            "选科沙盘", "xkpt",
            "学情诊断", "xqzd",
            "志愿分析", "zy");

    private static final HanyuPinyinOutputFormat FORMAT = new HanyuPinyinOutputFormat();

    static {
        FORMAT.setCaseType(HanyuPinyinCaseType.LOWERCASE);
        FORMAT.setToneType(HanyuPinyinToneType.WITHOUT_TONE);
    }

    /**
     * 生成基础 agentCode（不含去重序号）。
     *
     * @param module    模块名（升学评估/多元升学/选科沙盘/学情诊断）
     * @param chineseName 中文名
     * @return 如 sxpg_zhuanyeduibifenxi；未知模块前缀返回 chinese 拼音
     */
    public static String baseCode(String module, String chineseName) {
        String prefix = MODULE_PREFIX.getOrDefault(module, "");
        String pinyin = toPinyinSegment(chineseName);
        return pinyin.isEmpty() ? "" : prefix.isEmpty() ? pinyin : prefix + "_" + pinyin;
    }

    /**
     * 唯一化：若 base 已存在，追加 _2/_3… 直到唯一。
     *
     * @param base      基础 code
     * @param exists    存在性判定（查 DB）
     * @return 唯一 code
     */
    public static String uniqueCode(String base, Predicate<String> exists) {
        if (base == null || base.isEmpty()) {
            throw new IllegalArgumentException("无法生成 agentCode：中文名不能为空");
        }
        String candidate = base;
        int seq = 1;
        while (exists.test(candidate)) {
            seq++;
            candidate = base + "_" + seq;
        }
        return candidate;
    }

    /**
     * 中文名 → 拼音段（全拼小写、非字母数字转 _、连续合并、截断 30）。
     */
    static String toPinyinSegment(String name) {
        if (name == null || name.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : name.trim().toCharArray()) {
            if (Character.isLetterOrDigit(c) && c < 128) {
                sb.append(Character.toLowerCase(c));
            } else if (Character.isLetter(c)) {
                String py = toPinyin(c);
                if (py != null) {
                    sb.append(py);
                } else {
                    // 多音字/转换失败：跳过（保持可读性）
                }
            } else {
                // 标点/空格 → 下划线占位（后续合并）
                sb.append('_');
            }
        }
        // 合并连续下划线，去首尾
        String seg = sb.toString().replaceAll("_+", "_").replaceAll("^_|_$", "");
        // 截断 30
        if (seg.length() > 30) {
            seg = seg.substring(0, 30).replaceAll("_+$", "");
        }
        return seg;
    }

    private static String toPinyin(char c) {
        try {
            String[] arr = PinyinHelper.toHanyuPinyinStringArray(c, FORMAT);
            return arr != null && arr.length > 0 ? arr[0] : null;
        } catch (BadHanyuPinyinOutputFormatCombination e) {
            log.warn("[AgentCode] 拼音转换失败: char={}", c);
            return null;
        }
    }
}
