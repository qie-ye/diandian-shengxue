package com.fkw.reportengine.controller;

import com.fkw.common.ApiException;

/**
 * ATB 冲突异常 — 组件/模板草稿 save/publish 双校验 409 语义（API 设计 §一 拍板 #8）。
 *
 * <p>对齐 {@link PromptConflictException} 模式：携带当前草稿 revision / 当前发布版 / 变更人 / 变更时间，
 * 前端 409 冲突弹窗渲染 detail。
 */
public class BuilderConflictException extends ApiException {

    /** 当前草稿 revision（客户端应基于它重存） */
    private final Integer currentRevision;
    /** 当前发布版 */
    private final String currentVersion;
    /** 草稿最近更新人 */
    private final String draftUpdatedBy;
    /** 草稿最近更新时间（epoch ms） */
    private final Long draftUpdatedAt;

    public BuilderConflictException(String message, Integer currentRevision, String currentVersion,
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
