package com.fkw.common;

/**
 * 变量缺失异常
 * ErrorCode: 10201
 * 
 * 当模板渲染时发现必填变量缺失时抛出
 */
public class VariableMissingException extends ApiException {

    public VariableMissingException(String variableName) {
        super(ErrorCode.VARIABLE_MISSING.getCode(), "变量缺失: " + variableName);
    }

    public VariableMissingException(String variableName, String detail) {
        super(ErrorCode.VARIABLE_MISSING.getCode(), 
            "变量缺失: " + variableName + " - " + detail);
    }
}
