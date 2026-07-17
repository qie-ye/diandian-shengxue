package com.fkw.reportengine.datasource;

import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * 数据源适配器接口
 * 
 * 3种实现: SQL_LOCAL / REMOTE / BUILTIN
 * Registry模式: 自动注册、优先级排序、链式Fallback
 * 
 * 响应式: fetch()返回Mono<Map>，避免阻塞Netty线程。
 * 同步实现(SQL_LOCAL/BUILTIN)用Mono.fromCallable()包装。
 * 异步实现(REMOTE)直接透传WebClient的Mono。
 */
public interface DataSourceAdapter {

    /**
     * 适配器类型标识
     * @return "SQL_LOCAL" / "REMOTE" / "BUILTIN"
     */
    String getType();

    /**
     * 是否可用
     */
    default boolean isAvailable() {
        return true;
    }

    /**
     * 是否能处理指定类型（用于Fallback链）
     */
    default boolean canHandle(String type) {
        return getType().equalsIgnoreCase(type);
    }

    /**
     * 执行数据获取（响应式）
     * 
     * @param config 数据源配置（含SQL/URL/函数名等）
     * @param params 请求参数（studentId等）
     * @return 数据结果Mono，key对应模板变量名
     */
    Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params);

    /**
     * 获取优先级（数字越大优先级越高）
     */
    default int getPriority() {
        return 0;
    }
}
