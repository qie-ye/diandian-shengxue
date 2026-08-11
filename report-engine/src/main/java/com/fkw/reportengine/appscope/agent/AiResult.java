package com.fkw.reportengine.appscope.agent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 编排器输出 — 合成的 ai map + 全量 AgentMeta。
 *
 * <p>ai map 结构：成功 Agent 的输出键 → 正文；降级 Agent 的 outputKey → 降级标记；
 * {@code ai["meta"]} = AgentMeta 列表（含 overall 汇总）。
 */
public class AiResult {

    private final Map<String, Object> ai;
    private final List<AgentMeta> meta;

    public AiResult(Map<String, Object> ai, List<AgentMeta> meta) {
        this.ai = ai;
        this.meta = meta;
    }

    public Map<String, Object> getAi() { return ai; }
    public List<AgentMeta> getMeta() { return meta; }

    /** 便捷：构造仅含 meta 的空结果（全部降级时的兜底） */
    public static AiResult empty(List<AgentMeta> meta) {
        Map<String, Object> ai = new HashMap<>();
        ai.put("meta", meta);
        return new AiResult(ai, meta);
    }

    /** 便捷：全部降级时 meta 列表的构建辅助 */
    public static List<AgentMeta> newMetaList() {
        return new ArrayList<>();
    }
}
