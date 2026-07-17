package com.fkw.common;

/**
 * 模板不存在异常
 * ErrorCode: 10101
 */
public class TemplateNotFoundException extends ApiException {

    public TemplateNotFoundException(String templateCode) {
        super(ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "模板不存在: " + templateCode);
    }

    public TemplateNotFoundException(Long templateId) {
        super(ErrorCode.TEMPLATE_NOT_FOUND.getCode(), "模板不存在, ID: " + templateId);
    }
}
