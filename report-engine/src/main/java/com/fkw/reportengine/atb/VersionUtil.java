package com.fkw.reportengine.atb;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ATB 业务版本号工具 — v{大}.{小} 数值递增（v1.9 → v1.10），禁字符串比较。
 *
 * <p>语义对齐管理端设计 v1.3 §七：版本号仅用于展示与业务引用；排序/索引/查询一律用版本表自增 id。
 */
public final class VersionUtil {

    private static final Pattern VERSION_PATTERN = Pattern.compile("^v(\\d+)\\.(\\d+)$");

    private VersionUtil() {}

    /** 校验版本号格式（非法抛 IllegalArgumentException） */
    public static void validate(String version) {
        if (version == null || !VERSION_PATTERN.matcher(version).matches()) {
            throw new IllegalArgumentException("版本号格式非法: " + version + "（需 v{大}.{小}）");
        }
    }

    /** 下一版本号：v{大}.{小+1}（v1.9 → v1.10，小版本超过 99 进位大版本 v1.99 → v2.0） */
    public static String nextVersion(String current) {
        validate(current);
        Matcher m = VERSION_PATTERN.matcher(current);
        m.matches();
        int major = Integer.parseInt(m.group(1));
        int minor = Integer.parseInt(m.group(2));
        if (minor >= 99) {
            return "v" + (major + 1) + ".0";
        }
        return "v" + major + "." + (minor + 1);
    }

    /** 版本号比较：数值语义（v1.10 > v1.9）；等格式下按数值比较 */
    public static int compare(String a, String b) {
        validate(a);
        validate(b);
        Matcher ma = VERSION_PATTERN.matcher(a);
        Matcher mb = VERSION_PATTERN.matcher(b);
        ma.matches();
        mb.matches();
        int maJ = Integer.parseInt(ma.group(1)), maI = Integer.parseInt(ma.group(2));
        int mbJ = Integer.parseInt(mb.group(1)), mbI = Integer.parseInt(mb.group(2));
        if (maJ != mbJ) return Integer.compare(maJ, mbJ);
        return Integer.compare(maI, mbI);
    }
}
