package com.fkw.reportengine.atb.render;

import java.util.Map;

/**
 * ATB 渲染上下文 — 单次整页渲染的共享只读数据。
 *
 * <p>数据装配（DataBinder）从中解析 dataSource 三态：static 直取 / context 按路径 / agent 从 ai map 按路径。
 */
public class RenderContext {

    /** 报告数据上下文（context 绑定取数源；含 student/scores 等） */
    private final Map<String, Object> data;
    /** ai map（agent 绑定取数源；key = agentCode，对齐 outputKey=agentCode 拍板） */
    private final Map<String, Object> ai;

    public RenderContext(Map<String, Object> data, Map<String, Object> ai) {
        this.data = data == null ? Map.of() : data;
        this.ai = ai == null ? Map.of() : ai;
    }

    public Map<String, Object> data() {
        return data;
    }

    public Map<String, Object> ai() {
        return ai;
    }
}
