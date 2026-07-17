package com.fkw.common;

/**
 * AI校验失败异常
 * ErrorCode: 10601
 * 
 * FormatCheckHook或FactCheckHook校验失败时抛出
 */
public class AiCheckFailedException extends ApiException {

    public AiCheckFailedException(String detail) {
        super(ErrorCode.AI_CHECK_FAILED.getCode(), "AI校验失败: " + detail);
    }

    public AiCheckFailedException(String checkType, String detail) {
        super(ErrorCode.AI_CHECK_FAILED.getCode(), 
            "AI" + checkType + "校验失败: " + detail);
    }
}
