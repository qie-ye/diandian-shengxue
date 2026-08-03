package com.fkw.reportengine.orchestrator;

import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * 模块数据编排器接口
 *
 * 每个业务模块（高考/中考/艺考等）实现此接口，负责编排该模块所需的所有数据源。
 * 通过 OrchestratorRegistry 按 moduleCode 自动发现和路由。
 *
 * 编排职责:
 * - 并行/串行调用多个 DataSourceAdapter 获取数据
 * - 将各数据源结果合并为统一的上下文 Map
 * - 处理超时降级、空数据兜底
 */
public interface ModuleDataOrchestrator {

    /**
     * 获取模块编码
     *
     * @return 模块唯一标识（如"GAOKAO"、"ZHONGKAO"）
     */
    String getModuleCode();

    /**
     * 执行数据编排
     *
     * 根据输入参数并行获取该模块所需的全部数据源，合并为上下文Map返回。
     * 响应式设计：返回Mono避免阻塞调用线程。
     *
     * @param params 输入参数（含 studentId 等请求上下文）
     * @return 编排后的完整数据上下文Mono
     */
    Mono<Map<String, Object>> orchestrate(Map<String, Object> params);

    /**
     * 是否支持指定模块编码
     *
     * 默认按 moduleCode 忽略大小写匹配。
     *
     * @param moduleCode 模块编码
     * @return true 表示该编排器可处理此模块
     */
    default boolean supports(String moduleCode) {
        return getModuleCode().equalsIgnoreCase(moduleCode);
    }
}
