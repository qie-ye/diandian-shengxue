package com.fkw.reportengine.appscope.agent;

/**
 * Agent 执行结果。
 *
 * <p>由编排器（GenericAgentOrchestrator）按 fallback 策略生成：
 * <ul>
 *   <li>{@link #ok(String, Object)} 成功，outputKey → 正文；</li>
 *   <li>{@link #degraded(String, Throwable)} MARKER 降级（模板显示"该板块暂未生成"）；</li>
 *   <li>{@link #empty(String)} EMPTY 降级（模板隐藏该板块）。</li>
 * </ul>
 */
public class AgentResult {

    public enum Status { OK, DEGRADED, TIMEOUT, EMPTY }

    /** ai map 中的输出键（如 positioningText / scoreAnalysis / advice …） */
    private final String outputKey;
    /** 结构化输出内容（OK 时为 agent 返回的正文/对象） */
    private final Object content;
    /** 状态 */
    private final Status status;
    /** 降级/失败原因（仅 DEGRADED 时有意义） */
    private final String errorMessage;
    /** prompt 版本表自增 id（归因，拍板 #3；未命中 DB 为 0） */
    private final int promptVersion;

    private AgentResult(String outputKey, Object content, Status status, String errorMessage, int promptVersion) {
        this.outputKey = outputKey;
        this.content = content;
        this.status = status;
        this.errorMessage = errorMessage;
        this.promptVersion = promptVersion;
    }

    public static AgentResult ok(String outputKey, Object content) {
        return new AgentResult(outputKey, content, Status.OK, null, 0);
    }

    public static AgentResult ok(String outputKey, Object content, int promptVersion) {
        return new AgentResult(outputKey, content, Status.OK, null, promptVersion);
    }

    public static AgentResult degraded(String outputKey, Throwable t) {
        return new AgentResult(outputKey, null, Status.DEGRADED,
                t != null ? t.getMessage() : "agent degraded", 0);
    }

    public static AgentResult empty(String outputKey) {
        return new AgentResult(outputKey, null, Status.EMPTY, null, 0);
    }

    public String getOutputKey() { return outputKey; }
    public Object getContent() { return content; }
    public Status getStatus() { return status; }
    public String getErrorMessage() { return errorMessage; }
    public int getPromptVersion() { return promptVersion; }

    public boolean isOk() { return status == Status.OK; }
}
