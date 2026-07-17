package com.fkw.reportengine.appscope.core;

import io.agentscope.core.agent.RuntimeContext;

/**
 * RuntimeContext 工厂 — 每次 Agent 调用创建独立会话
 */
public final class RuntimeContextFactory {

    private RuntimeContextFactory() {}

    public static RuntimeContext create(String userId, String sessionId) {
        return RuntimeContext.builder()
                .userId(userId)
                .sessionId(sessionId)
                .build();
    }

    public static RuntimeContext create(String sessionId) {
        return RuntimeContext.builder()
                .sessionId(sessionId)
                .build();
    }
}
