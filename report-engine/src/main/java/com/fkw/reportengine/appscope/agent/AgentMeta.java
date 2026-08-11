package com.fkw.reportengine.appscope.agent;

/**
 * Agent 执行元数据 — 质量埋点载体（规则 4）。
 *
 * <p>每个 Agent 执行必须产生一条 AgentMeta，由编排器统一收集并异步写入 agent_execution_log；
 * 禁止各 Agent 自行决定是否记录。字段不含学生明细（姓名/学校/成绩），只落 taskId 与指标。
 */
public class AgentMeta {

    /** 所属生成任务 ID */
    private final String taskId;
    /** 模板 code */
    private final String templateCode;
    /** Agent code */
    private final String agentCode;
    /** prompt 版本（prompt 版本表本轮不建，记常量 1） */
    private final int promptVersion;
    /** 模型标识（来自 agent_config，可为空） */
    private final String model;
    /** 状态：OK / DEGRADED / TIMEOUT / ERROR */
    private final String status;
    /** 耗时 ms */
    private final long latencyMs;
    /** 输入 token（模型未返回时 0） */
    private final int tokensIn;
    /** 输出 token */
    private final int tokensOut;
    /** 输出内容长度 */
    private final int outputLength;
    /** fallback 类型：MARKER / EMPTY / FAIL（未降级为 null） */
    private final String fallbackType;
    /** 失败/降级原因（可为空） */
    private final String errorMessage;

    public AgentMeta(String taskId, String templateCode, String agentCode, int promptVersion,
                     String model, String status, long latencyMs, int tokensIn, int tokensOut,
                     int outputLength, String fallbackType, String errorMessage) {
        this.taskId = taskId;
        this.templateCode = templateCode;
        this.agentCode = agentCode;
        this.promptVersion = promptVersion;
        this.model = model;
        this.status = status;
        this.latencyMs = latencyMs;
        this.tokensIn = tokensIn;
        this.tokensOut = tokensOut;
        this.outputLength = outputLength;
        this.fallbackType = fallbackType;
        this.errorMessage = errorMessage;
    }

    public String getTaskId() { return taskId; }
    public String getTemplateCode() { return templateCode; }
    public String getAgentCode() { return agentCode; }
    public int getPromptVersion() { return promptVersion; }
    public String getModel() { return model; }
    public String getStatus() { return status; }
    public long getLatencyMs() { return latencyMs; }
    public int getTokensIn() { return tokensIn; }
    public int getTokensOut() { return tokensOut; }
    public int getOutputLength() { return outputLength; }
    public String getFallbackType() { return fallbackType; }
    public String getErrorMessage() { return errorMessage; }
}
