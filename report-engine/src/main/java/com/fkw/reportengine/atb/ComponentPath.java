package com.fkw.reportengine.atb;

import java.util.List;
import java.util.regex.Pattern;

/**
 * dataSource.path 解析器 — 点号路径 + 数组下标（Schema 规范 §6.2）。
 *
 * <p>语法：{@code a.b[0].c}；禁止表达式/函数/通配——{@code $}、{@code ?}、{@code *} 出现即非法。
 * <p>纯静态工具，不依赖 Jackson：{@link #resolve} 按 Object/Map/List 逐段取值。
 */
public final class ComponentPath {

    /** 非法字符：$ ? *（表达式/函数/通配） */
    private static final Pattern ILLEGAL = Pattern.compile("[$?*]");

    /** 合法路径：标识符(.标识符 | [非负整数])* */
    private static final Pattern VALID = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*|\\[\\d+])*$");

    private ComponentPath() {}

    /** 路径是否合法（null/空白 视为合法空路径——path 可选） */
    public static boolean isValid(String path) {
        if (path == null || path.isBlank()) return true;
        if (ILLEGAL.matcher(path).find()) return false;
        return VALID.matcher(path).matches();
    }

    /**
     * 按路径取值。
     *
     * @param root 根对象（Map / List / 任意）
     * @param path 路径；null/空白 = 根本身
     * @return 命中值；路径断裂或非法 = null
     */
    public static Object resolve(Object root, String path) {
        if (path == null || path.isBlank()) return root;
        if (!isValid(path)) return null;
        Object cur = root;
        int i = 0, n = path.length();
        while (i < n && cur != null) {
            char c = path.charAt(i);
            if (c == '.') {
                i++;
            }
            if (i < n && path.charAt(i) == '[') {
                int close = path.indexOf(']', i);
                if (close < 0) return null;
                int idx;
                try {
                    idx = Integer.parseInt(path.substring(i + 1, close));
                } catch (NumberFormatException e) {
                    return null;
                }
                cur = (cur instanceof List<?> list && idx >= 0 && idx < list.size()) ? list.get(idx) : null;
                i = close + 1;
            } else {
                int j = i;
                while (j < n && path.charAt(j) != '.' && path.charAt(j) != '[') j++;
                if (j == i) return null;
                String key = path.substring(i, j);
                cur = (cur instanceof java.util.Map<?, ?> map) ? map.get(key) : null;
                i = j;
            }
        }
        return cur;
    }
}
