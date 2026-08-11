package com.fkw.reportengine.appscope.agent;

/**
 * 模型网关抽象 — 让 GenericPromptAgent 可测试、可替换模型实现。
 *
 * <p>生产实现：{@link AgentScopeModelGateway}（复用 AgentScope ReActAgent）。
 * 测试：mock 本接口，断言 prompt 渲染内容与注入防护。
 */
public interface ModelGateway {

    /**
     * 调用模型。
     *
     * @param systemPrompt 系统指令（不含用户数据，防注入）
     * @param userContent  用户数据（来自 ReportContext 白名单序列化）
     * @param ctx          执行上下文（会话归属）
     * @return 模型输出文本；失败可抛异常（由编排器按 fallback 降级）
     */
    String call(String systemPrompt, String userContent, ReportContext ctx);
}
