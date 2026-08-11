package com.fkw.reportengine.appscope.agent;

/**
 * Agent 配置规格 — 来自模板表 agent_config JSON。
 *
 * <p>字段说明：
 * <ul>
 *   <li>{@code agentCode}：Agent 唯一标识（AgentRegistry 索引键）；</li>
 *   <li>{@code outputKey}：ai map 中的输出键（如 positioningText / scoreAnalysis …）；</li>
 *   <li>{@code timeoutSeconds}：独立超时，默认 45s；</li>
 *   <li>{@code fallback}：MARKER（降级标记进模板）/ EMPTY（板块隐藏）/ FAIL（整任务失败）；</li>
 *   <li>{@code parallelGroup}：预留，v1 全并行（默认全 0）；</li>
 *   <li>{@code condition}：预留，v1 恒 true（如 "gradeLevel >= 11"，需快照归一化数值年级）。</li>
 * </ul>
 */
public class AgentSpec {

    public enum Fallback { MARKER, EMPTY, FAIL }

    private final String agentCode;
    private final String outputKey;
    private final int timeoutSeconds;
    private final Fallback fallback;
    private final int parallelGroup;
    private final String condition;

    public AgentSpec(String agentCode, String outputKey, int timeoutSeconds,
                     Fallback fallback, int parallelGroup, String condition) {
        this.agentCode = agentCode;
        this.outputKey = outputKey;
        this.timeoutSeconds = timeoutSeconds;
        this.fallback = fallback;
        this.parallelGroup = parallelGroup;
        this.condition = condition;
    }

    public String getAgentCode() { return agentCode; }
    public String getOutputKey() { return outputKey; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public Fallback getFallback() { return fallback; }
    public int getParallelGroup() { return parallelGroup; }
    public String getCondition() { return condition; }
}
