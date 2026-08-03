package com.fkw.reportengine.datasource;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * BUILTIN数据源适配器
 *
 * 内置函数适配器，提供无需外部调用的常用函数：
 * - getCurrentDate: 获取当前日期
 * - getCurrentDateTime: 获取当前日期时间
 * - formatNumber: 格式化数字
 */
@Slf4j
@Component
public class BuiltinFunctionAdapter implements DataSourceAdapter {

    // DateTimeFormatter线程安全，可复用（避免每次创建新实例）
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 函数注册表，key为函数名，value为函数实现 */
    private final Map<String, Function<Map<String, Object>, Object>> functions = new HashMap<>();

    public BuiltinFunctionAdapter() {
        registerFunctions();
    }

    @Override
    public String getType() {
        return "BUILTIN";
    }

    @Override
    public int getPriority() {
        return 100; // 高优先级
    }

    @Override
    @SuppressWarnings("unchecked")
    public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
        return Mono.fromCallable(() -> doFetch(config, params));
    }

    /**
     * 执行内置函数调用
     *
     * @param config 数据源配置，需包含 "function"（函数名）和可选的 "resultKey"（结果键名）
     * @param params 请求参数，传递给目标函数
     * @return 包含函数执行结果的单键Map
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> doFetch(Map<String, Object> config, Map<String, Object> params) {
        String functionName = (String) config.get("function");
        String resultKey = (String) config.getOrDefault("resultKey", "result");

        Function<Map<String, Object>, Object> func = functions.get(functionName);
        if (func == null) {
            log.error("[BUILTIN] 未知函数: {}", functionName);
            return Map.of(resultKey, null);
        }

        try {
            Object result = func.apply(params);
            return Map.of(resultKey, result);
        } catch (Exception e) {
            log.error("[BUILTIN] 函数执行失败: function={}, error={}", functionName, e.getMessage());
            return Map.of(resultKey, null);
        }
    }

    /**
     * 注册所有内置函数
     * 包括日期工具和数值格式化函数
     */
    private void registerFunctions() {
        // getCurrentDate: 返回当前日期字符串
        functions.put("getCurrentDate", params ->
            LocalDateTime.now().format(DATE_FMT));

        // getCurrentDateTime: 返回当前日期时间字符串
        functions.put("getCurrentDateTime", params ->
            LocalDateTime.now().format(DATETIME_FMT));

        // formatNumber: 格式化数字
        functions.put("formatNumber", params -> {
            Number number = (Number) params.get("number");
            String pattern = (String) params.getOrDefault("pattern", "#,##0.00");
            if (number == null) return null;
            return String.format(pattern.replace("#,##0", "%,.0f").replace("0.00", ".2f"), number.doubleValue());
        });
    }
}
