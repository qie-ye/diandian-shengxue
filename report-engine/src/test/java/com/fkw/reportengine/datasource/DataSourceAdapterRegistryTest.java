package com.fkw.reportengine.datasource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 数据源适配器注册中心单元测试
 * 
 * 测试覆盖:
 * - 适配器注册
 * - 按类型解析
 * - Fallback链
 * - 优先级覆盖
 */
class DataSourceAdapterRegistryTest {

    private DataSourceAdapterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new DataSourceAdapterRegistry();
    }

    @Test
    @DisplayName("注册单个适配器应成功")
    void register_SingleAdapter_Success() {
        TestAdapter adapter = new TestAdapter("TEST", 0);
        registry.register(adapter, 0);
        
        DataSourceAdapter resolved = registry.resolve("TEST");
        assertNotNull(resolved);
        assertEquals("TEST", resolved.getType());
    }

    @Test
    @DisplayName("高优先级应覆盖低优先级同名适配器")
    void register_HighPriorityOverridesLowPriority() {
        TestAdapter low = new TestAdapter("TEST", 0);
        TestAdapter high = new TestAdapter("TEST", 100);
        
        registry.register(low, 0);
        registry.register(high, 100);
        
        DataSourceAdapter resolved = registry.resolve("TEST");
        assertEquals(100, ((TestAdapter) resolved).getPriorityValue());
    }

    @Test
    @DisplayName("低优先级不应覆盖高优先级同名适配器")
    void register_LowPriorityDoesNotOverrideHighPriority() {
        TestAdapter high = new TestAdapter("TEST", 100);
        TestAdapter low = new TestAdapter("TEST", 0);
        
        registry.register(high, 100);
        registry.register(low, 0);
        
        DataSourceAdapter resolved = registry.resolve("TEST");
        assertEquals(100, ((TestAdapter) resolved).getPriorityValue());
    }

    @Test
    @DisplayName("解析不存在类型应返回Fallback适配器")
    void resolve_NonExistentType_ReturnsFallback() {
        DataSourceAdapter fallback = registry.resolve("NON_EXISTENT");
        assertNotNull(fallback);
        
        Map<String, Object> result = fallback.fetch(Map.of("resultKey", "data"), Map.of()).block();
        assertNotNull(result);
    }

    @Test
    @DisplayName("获取可用类型列表")
    void getAvailableTypes_ReturnsTypes() {
        registry.register(new TestAdapter("SQL_LOCAL", 90), 90);
        registry.register(new TestAdapter("REMOTE", 80), 80);
        registry.register(new TestAdapter("BUILTIN", 100), 100);
        
        var types = registry.getAvailableTypes();
        assertEquals(3, types.size());
        assertTrue(types.contains("SQL_LOCAL"));
        assertTrue(types.contains("REMOTE"));
        assertTrue(types.contains("BUILTIN"));
    }

    // 测试用的适配器实现
    private static class TestAdapter implements DataSourceAdapter {
        private final String type;
        private final int priorityValue;

        TestAdapter(String type, int priorityValue) {
            this.type = type;
            this.priorityValue = priorityValue;
        }

        @Override
        public String getType() {
            return type;
        }

        @Override
        public int getPriority() {
            return priorityValue;
        }

        @Override
        public Mono<Map<String, Object>> fetch(Map<String, Object> config, Map<String, Object> params) {
            return Mono.just(Map.of("result", "test"));
        }

        public int getPriorityValue() {
            return priorityValue;
        }
    }
}
