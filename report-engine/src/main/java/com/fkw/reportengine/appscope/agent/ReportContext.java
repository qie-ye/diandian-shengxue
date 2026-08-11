package com.fkw.reportengine.appscope.agent;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Agent 执行上下文 — 只读数据快照。
 *
 * <p>数据在任务提交时由 report-engine 一次性拉齐（前端传入或 dataView 采集），
 * Agent 执行与二次渲染只读本快照，禁止查库/调远程接口（规则 2）。
 *
 * <p>访问约定：{@code ctx.get("student")} / {@code ctx.get("sxpg")} / {@code ctx.get("scores")}，
 * 缺失时返回空 map / 空 list，由 Agent 与模板按 {@code ??} 判空降级。
 */
public class ReportContext {

    private final Long userId;
    private final Long studentId;
    private final Integer level;
    private final String templateCode;
    private final Map<String, Object> data;

    public ReportContext(Long userId, Long studentId, Integer level, String templateCode,
                         Map<String, Object> data) {
        this.userId = userId;
        this.studentId = studentId;
        this.level = level;
        this.templateCode = templateCode;
        this.data = data != null ? data : Collections.emptyMap();
    }

    /** 按 key 读取数据快照中的值，缺失返回 null */
    public Object get(String key) {
        return data.get(key);
    }

    /** 读取学生档案快照（student map），缺失返回空 map */
    @SuppressWarnings("unchecked")
    public Map<String, Object> student() {
        Object s = data.get("student");
        return s instanceof Map ? (Map<String, Object>) s : Collections.emptyMap();
    }

    /** 读取升学评估定位结果快照（sxpg map），缺失返回空 map */
    @SuppressWarnings("unchecked")
    public Map<String, Object> sxpg() {
        Object s = data.get("sxpg");
        return s instanceof Map ? (Map<String, Object>) s : Collections.emptyMap();
    }

    /** 读取成绩快照列表（scores list），缺失返回空 list */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> scores() {
        Object s = data.get("scores");
        return s instanceof List ? (List<Map<String, Object>>) s : Collections.emptyList();
    }

    public Long getUserId() { return userId; }
    public Long getStudentId() { return studentId; }
    public Integer getLevel() { return level; }
    public String getTemplateCode() { return templateCode; }
}
