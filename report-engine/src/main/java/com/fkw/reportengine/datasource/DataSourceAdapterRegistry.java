package com.fkw.reportengine.datasource;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 数据源适配器注册中心
 * 
 * 借鉴handlebars.java的Registry模式：
 * - 自动扫描注册所有Adapter Bean
 * - 优先级排序（高优先级覆盖低优先级同名type）
 * - 链式Fallback（主适配器不可用时降级到下一个）
 */
@Slf4j
@Component
public class DataSourceAdapterRegistry {

    private final List<AdapterRegistration> registrations = new ArrayList<>();
    private final Map<String, DataSourceAdapter> typeIndex = new HashMap<>();

    @Autowired
    private List<DataSourceAdapter> adapters;

    /**
     * 自动注册所有Adapter Bean
     */
    @PostConstruct
    public void init() {
        if (adapters != null) {
            adapters.forEach(a -> register(a, a.getPriority()));
            log.info("[AdapterRegistry] 注册完成，共{}个适配器: {}",
                registrations.size(),
                registrations.stream().map(r -> r.getAdapter().getType()).collect(Collectors.joining(", ")));
        }
    }

    /**
     * 注册适配器
     * 
     * @param adapter 适配器实例
     * @param priority 优先级（数字越大优先级越高）
     */
    public void register(DataSourceAdapter adapter, int priority) {
        String type = adapter.getType();

        if (typeIndex.containsKey(type)) {
            Optional<AdapterRegistration> existingOpt = findRegistration(type);
            if (existingOpt.isPresent() && priority <= existingOpt.get().getPriority()) {
                log.debug("[AdapterRegistry] {}适配器已存在且优先级更高，跳过注册", type);
                return; // 不覆盖
            }
            // 移除旧的
            existingOpt.ifPresent(registrations::remove);
        }

        AdapterRegistration reg = new AdapterRegistration(adapter, priority);
        registrations.add(reg);
        typeIndex.put(type, adapter);

        // 按优先级降序排序
        registrations.sort(Comparator.comparingInt(AdapterRegistration::getPriority).reversed());

        log.info("[AdapterRegistry] 注册适配器: type={}, priority={}", type, priority);
    }

    /**
     * 获取适配器
     * 
     * @param type 适配器类型
     * @return 对应适配器，找不到返回兜底适配器
     */
    public DataSourceAdapter resolve(String type) {
        return resolve(type, true);
    }

    /**
     * 获取适配器（支持Fallback链）
     * 
     * @param type 适配器类型
     * @param allowFallback 是否允许Fallback
     * @return 对应适配器
     */
    public DataSourceAdapter resolve(String type, boolean allowFallback) {
        DataSourceAdapter primary = typeIndex.get(type);
        if (primary != null && primary.isAvailable()) {
            return primary;
        }

        if (!allowFallback) {
            return fallbackAdapter();
        }

        // Fallback链：找下一个能处理该类型的适配器
        for (AdapterRegistration reg : registrations) {
            DataSourceAdapter adapter = reg.getAdapter();
            if (adapter.canHandle(type) && adapter.isAvailable()) {
                log.warn("[AdapterRegistry] 主适配器[{}]不可用，Fallback到[{}]", type, adapter.getType());
                return adapter;
            }
        }

        log.error("[AdapterRegistry] 无可用适配器处理类型: {}", type);
        return fallbackAdapter();
    }

    /**
     * 获取所有可用的适配器类型
     */
    public List<String> getAvailableTypes() {
        return registrations.stream()
            .map(r -> r.getAdapter().getType())
            .distinct()
            .collect(Collectors.toList());
    }

    /**
     * 兜底适配器：返回空数据
     */
    private DataSourceAdapter fallbackAdapter() {
        return new DataSourceAdapter() {
            @Override
            public String getType() {
                return "FALLBACK";
            }

            @Override
            public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
                String resultKey = (String) config.getOrDefault("resultKey", "data");
                log.warn("[FallbackAdapter] 返回空数据, resultKey={}", resultKey);
                return Mono.just(Map.of(resultKey, Collections.emptyList()));
            }
        };
    }

    private Optional<AdapterRegistration> findRegistration(String type) {
        return registrations.stream()
            .filter(r -> r.getAdapter().getType().equals(type))
            .findFirst();
    }

    /**
     * 适配器注册包装类
     */
    private static class AdapterRegistration {
        private final DataSourceAdapter adapter;
        private final int priority;

        AdapterRegistration(DataSourceAdapter adapter, int priority) {
            this.adapter = adapter;
            this.priority = priority;
        }

        DataSourceAdapter getAdapter() {
            return adapter;
        }

        int getPriority() {
            return priority;
        }
    }
}
