package com.fkw.reportengine.atb;

import java.util.List;

/**
 * ATB 校验报告 — ComponentTreeValidator / ComponentSchemaValidator 的统一输出模型。
 *
 * <p>级别语义（Schema 规范 §十二）：
 * <ul>
 *   <li>{@code HARD}：拒绝保存（树/契约的结构性损坏）；</li>
 *   <li>{@code SOFT}：标红可存，发布门禁拒发；</li>
 *   <li>{@code WARN}：提示性告警（如 context 绑定未核验、output_schema 未声明），不阻断任何流程。</li>
 * </ul>
 */
public class AtbValidation {

    /** 问题级别 */
    public enum Level { HARD, SOFT, WARN }

    /** 单条问题 */
    public record Issue(Level level, String nodeId, String componentCode, String field, String code, String message) {
        @Override
        public String toString() {
            return "[" + level + "] " + (nodeId != null ? nodeId + " " : "")
                    + (componentCode != null ? "(" + componentCode + ") " : "")
                    + (field != null ? field + ": " : "") + code + " — " + message;
        }
    }

    private final List<Issue> issues;

    public AtbValidation(List<Issue> issues) {
        this.issues = issues == null ? List.of() : List.copyOf(issues);
    }

    /** 全部问题（含 WARN）— getter 供 Jackson 序列化为 "issues"（API 设计 §3.2 契约，save/validate 响应消费） */
    public List<Issue> getIssues() {
        return issues;
    }

    /** 全部问题（含 WARN） */
    public List<Issue> all() {
        return issues;
    }

    public boolean hasHard() {
        return issues.stream().anyMatch(i -> i.level() == Level.HARD);
    }

    public boolean hasSoft() {
        return issues.stream().anyMatch(i -> i.level() == Level.SOFT);
    }

    public List<Issue> hard() {
        return issues.stream().filter(i -> i.level() == Level.HARD).toList();
    }

    public List<Issue> soft() {
        return issues.stream().filter(i -> i.level() == Level.SOFT).toList();
    }

    public List<Issue> warns() {
        return issues.stream().filter(i -> i.level() == Level.WARN).toList();
    }

    /** 是否可直接保存（无 HARD）——save 是存状态，SOFT/WARN 均可存 */
    public boolean savable() {
        return !hasHard();
    }

    /** 是否通过发布门禁（无 HARD 且无 SOFT；WARN 不阻断） */
    public boolean publishable() {
        return !hasHard() && !hasSoft();
    }

    public static AtbValidation of(Issue... issues) {
        return new AtbValidation(List.of(issues));
    }

    public static AtbValidation empty() {
        return new AtbValidation(List.of());
    }
}
