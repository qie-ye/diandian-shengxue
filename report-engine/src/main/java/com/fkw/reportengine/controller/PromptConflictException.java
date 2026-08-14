package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;

/**
 * 提示词版本冲突异常 — publish/save 双校验 409 语义。
 *
 * <p>携带当前草稿 revision / 当前发布版 / 变更人 / 变更时间，供前端 409 冲突弹窗渲染
 * （设计 v1.3 §四.3：revision/baseVersion 陈旧 → HTTP 409 + 结构化 detail）。
 */
public class PromptConflictException extends ApiException {

    /** 当前草稿 revision（客户端应基于它重存） */
    private final Integer currentRevision;
    /** 当前发布版 */
    private final String currentVersion;
    /** 草稿最近更新人 */
    private final String draftUpdatedBy;
    /** 草稿最近更新时间（epoch ms） */
    private final Long draftUpdatedAt;

    public PromptConflictException(String message, Integer currentRevision, String currentVersion,
                                   String draftUpdatedBy, Long draftUpdatedAt) {
        super(409, message);
        this.currentRevision = currentRevision;
        this.currentVersion = currentVersion;
        this.draftUpdatedBy = draftUpdatedBy;
        this.draftUpdatedAt = draftUpdatedAt;
    }

    public Integer getCurrentRevision() { return currentRevision; }
    public String getCurrentVersion() { return currentVersion; }
    public String getDraftUpdatedBy() { return draftUpdatedBy; }
    public Long getDraftUpdatedAt() { return draftUpdatedAt; }
}
