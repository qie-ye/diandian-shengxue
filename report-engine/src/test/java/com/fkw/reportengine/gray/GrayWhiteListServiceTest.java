package com.fkw.reportengine.gray;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 灰度白名单服务单元测试
 *
 * 测试覆盖:
 * - 添加/移除/批量添加白名单
 * - 查询白名单列表和人数
 * - 清空白名单
 * - Redis 异常降级
 */
@ExtendWith(MockitoExtension.class)
class GrayWhiteListServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private SetOperations<String, String> setOperations;

    private GrayWhiteListService service;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOperations);
        service = new GrayWhiteListService(redisTemplate);
    }

    @Test
    @DisplayName("添加单个用户到白名单")
    void addToWhiteList_Success() {
        when(setOperations.add(anyString(), anyString())).thenReturn(1L);
        when(redisTemplate.expire(anyString(), anyLong(), any())).thenReturn(true);

        service.addToWhiteList("report_v1", 10001L, "VERSION");

        verify(setOperations).add(eq("gray:whitelist:report_v1:VERSION"), eq("10001"));
        verify(redisTemplate).expire(eq("gray:whitelist:report_v1:VERSION"), eq(30L), eq(TimeUnit.DAYS));
    }

    @Test
    @DisplayName("从白名单移除用户")
    void removeFromWhiteList_Success() {
        when(setOperations.remove(anyString(), any())).thenReturn(1L);

        service.removeFromWhiteList("report_v1", 10001L, "AGENT");

        verify(setOperations).remove(eq("gray:whitelist:report_v1:AGENT"), eq("10001"));
    }

    @Test
    @DisplayName("批量添加白名单")
    void addBatch_Success() {
        doReturn(3L).when(setOperations).add(anyString(), any(), any(), any());

        service.addBatch("report_v1", Set.of(10001L, 10002L, 10003L), "VERSION");

        verify(setOperations).add(eq("gray:whitelist:report_v1:VERSION"),
            anyString(), anyString(), anyString());
        verify(redisTemplate).expire(eq("gray:whitelist:report_v1:VERSION"), eq(30L), eq(TimeUnit.DAYS));
    }

    @Test
    @DisplayName("批量添加空集合不调用Redis")
    void addBatch_EmptySet_NoRedisCall() {
        service.addBatch("report_v1", Set.of(), "VERSION");
        service.addBatch("report_v1", null, "VERSION");

        verify(setOperations, never()).add(anyString(), any());
    }

    @Test
    @DisplayName("查询白名单用户列表")
    void getWhiteList_ReturnsUserIds() {
        when(setOperations.members("gray:whitelist:report_v1:VERSION"))
            .thenReturn(Set.of("10001", "10002", "10003"));

        Set<Long> result = service.getWhiteList("report_v1", "VERSION");

        assertEquals(3, result.size());
        assertTrue(result.contains(10001L));
        assertTrue(result.contains(10002L));
        assertTrue(result.contains(10003L));
    }

    @Test
    @DisplayName("查询白名单返回空时返回空集合")
    void getWhiteList_NullReturnsEmpty() {
        when(setOperations.members("gray:whitelist:report_v1:VERSION")).thenReturn(null);

        Set<Long> result = service.getWhiteList("report_v1", "VERSION");

        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("查询白名单人数")
    void getWhiteListSize_ReturnsCount() {
        when(redisTemplate.opsForSet().size("gray:whitelist:report_v1:VERSION")).thenReturn(5L);

        Long size = service.getWhiteListSize("report_v1", "VERSION");

        assertEquals(5L, size);
    }

    @Test
    @DisplayName("清空白名单")
    void clearWhiteList_Success() {
        when(redisTemplate.delete(anyString())).thenReturn(true);

        service.clearWhiteList("report_v1", "AGENT");

        verify(redisTemplate).delete("gray:whitelist:report_v1:AGENT");
    }

    @Test
    @DisplayName("检查用户是否在白名单中")
    void isWhiteListed_ReturnsTrue() {
        when(setOperations.isMember("gray:whitelist:report_v1:VERSION", "10001")).thenReturn(true);

        assertTrue(service.isWhiteListed("report_v1", 10001L, "VERSION"));
    }

    @Test
    @DisplayName("检查用户不在白名单中")
    void isWhiteListed_ReturnsFalse() {
        when(setOperations.isMember("gray:whitelist:report_v1:VERSION", "99999")).thenReturn(false);

        assertFalse(service.isWhiteListed("report_v1", 99999L, "VERSION"));
    }

    @Test
    @DisplayName("Redis异常时isWhiteListed降级返回false")
    void isWhiteListed_RedisException_ReturnsFalse() {
        when(setOperations.isMember(anyString(), anyString()))
            .thenThrow(new RuntimeException("Redis连接失败"));

        assertFalse(service.isWhiteListed("report_v1", 10001L, "VERSION"));
    }
}
