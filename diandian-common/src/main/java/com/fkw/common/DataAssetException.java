package com.fkw.common;

/**
 * data-asset服务调用异常
 * ErrorCode: 10801
 * 
 * report-engine调用data-asset服务失败时抛出
 */
public class DataAssetException extends ApiException {

    public DataAssetException(String message) {
        super(ErrorCode.DATA_ASSET_CALL_FAILED.getCode(), message);
    }

    public DataAssetException(String message, Throwable cause) {
        super(ErrorCode.DATA_ASSET_CALL_FAILED.getCode(), message, cause);
    }

    public DataAssetException(String operation, String detail) {
        super(ErrorCode.DATA_ASSET_CALL_FAILED.getCode(), 
            "data-asset调用失败[" + operation + "]: " + detail);
    }
}
