package com.fkw.reportengine.appscope.agent;

import com.fkw.reportengine.appscope.core.RuntimeContextFactory;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AgentScope 模型网关 — 复用现有 ReActAgent 基础设施（AgentScope 2.0）。
 *
 * <p>每次调用构建独立 ReActAgent（sysPrompt 为系统指令），用户数据只进 user 消息（规则 6）。
 * 45s 超时 + 1 次重试，失败抛异常由编排器按 fallback 降级。
 *
 * <p><b>V0 第0步（观测性补全）</b>：成功路径补日志 —— INFO 打 agent/长度/耗时，DEBUG 打完整
 * system prompt + 脱敏截断的 userContent + 截断的模型原始输出，让 V0 三刀的效果可肉眼验收。
 * 脱敏规则（守 TASK-205"日志禁落学生明细"）：name/highSchoolName/schoolName 的值一律掩码。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.enabled", havingValue = "true", matchIfMissing = false)
public class AgentScopeModelGateway implements ModelGateway {

    private static final Duration TIMEOUT = Duration.ofSeconds(45);

    /** 学生明细字段：日志一律掩码（TASK-205） */
    private static final Pattern PII_KEYS = Pattern.compile(
            "(?i)(\"(?:name|highSchoolName|schoolName|studentName)\"\\s*:\\s*\")[^\"]*(\")");

    private final OpenAIChatModel model;

    /** 文件知识库专用 Toolkit（仅 KnowledgeFileTool；可选注入，无 AgentScope 环境为 null 不影响调用） */
    @Autowired(required = false)
    @Qualifier("knowledgeToolkit")
    private Toolkit knowledgeToolkit;

    public AgentScopeModelGateway(OpenAIChatModel model) {
        this.model = model;
    }

    @Override
    public String call(String systemPrompt, String userContent, ReportContext ctx) {
        if (model == null) {
            throw new IllegalStateException("AgentScope 模型未配置（agentscope.enabled 或 api-key 缺失）");
        }
        String agentName = "sxpg-" + safeName(ctx.getTemplateCode());
        log.info("[AgentScopeModelGateway] 调用开始 agent={} sysLen={} userLen={}", agentName,
                systemPrompt == null ? 0 : systemPrompt.length(),
                userContent == null ? 0 : userContent.length());
        if (log.isDebugEnabled()) {
            log.debug("[AgentScopeModelGateway] systemPrompt: {}", systemPrompt);
            log.debug("[AgentScopeModelGateway] userContent(脱敏截断): {}", sanitize(userContent, 800));
        }

        var builder = ReActAgent.builder()
                .name(agentName)
                .sysPrompt(systemPrompt)
                .model(model)
                // 文件知识库工具寻道需要 list_files→read_file 的 ReAct 轮次，maxIters 放宽到 6；
                // 无工具时模型一轮直接出结果，maxIters 只是上限不抬高成本
                .maxIters(6)
                .maxRetries(1);
        if (knowledgeToolkit != null) {
            builder.toolkit(knowledgeToolkit);
        }
        ReActAgent agent = builder.build();

        // 会话隔离：每次调用使用唯一 sessionId，并以唯一 sessionUser 作为 AgentScope 记忆维度，
        // 避免同一 userId 连续生成多份报告时会话记忆被复用/串数据（表现为报告内容错乱）。
        String sessionId = "sxpg_" + ctx.getStudentId() + "_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        String sessionUser = "sxpg_" + ctx.getStudentId() + "_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        long start = System.currentTimeMillis();
        Msg result = agent.call(List.of(new UserMessage(userContent)),
                        RuntimeContextFactory.create(sessionUser, sessionId))
                .timeout(TIMEOUT)
                .onErrorResume(e -> {
                    log.warn("[AgentScopeModelGateway] Agent 调用超时/失败: {}, error={}",
                            sessionId, e.getMessage());
                    return null;
                })
                .block();

        if (result != null && result.getTextContent() != null && !result.getTextContent().isBlank()) {
            String out = result.getTextContent();
            log.info("[AgentScopeModelGateway] 调用完成 agent={} outLen={} 耗时={}ms", agentName,
                    out.length(), System.currentTimeMillis() - start);
            log.debug("[AgentScopeModelGateway] 模型原始输出(截断): {}", truncate(out, 1000));
            return out;
        }
        throw new IllegalStateException("Agent 返回空结果: sessionId=" + sessionId);
    }

    /** 掩码学生明细 + 截断 */
    private static String sanitize(String s, int max) {
        if (s == null) return "null";
        String masked = PII_KEYS.matcher(s).replaceAll("$1***$2");
        return truncate(masked, max);
    }

    private static String truncate(String s, int max) {
        if (s == null) return "null";
        return s.length() > max ? s.substring(0, max) + "...(len=" + s.length() + ")" : s;
    }

    private String safeName(String code) {
        if (code == null) return "report";
        return code.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
