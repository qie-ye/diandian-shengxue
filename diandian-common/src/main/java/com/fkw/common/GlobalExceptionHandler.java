package com.fkw.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器
 * 
 * 统一捕获所有异常，转换为ApiResponse返回。
 * 禁止在业务代码中捕获后静默吞异常。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常 - 已知错误
     */
    @ExceptionHandler(ApiException.class)
    public ApiResponse<Void> handleApiException(ApiException e, HttpServletRequest request) {
        log.warn("业务异常: code={}, message={}, uri={}", 
            e.getCode(), e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * 模板不存在异常
     */
    @ExceptionHandler(TemplateNotFoundException.class)
    public ApiResponse<Void> handleTemplateNotFound(TemplateNotFoundException e, HttpServletRequest request) {
        log.warn("模板不存在: {}, uri={}", e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * 变量缺失异常
     */
    @ExceptionHandler(VariableMissingException.class)
    public ApiResponse<Void> handleVariableMissing(VariableMissingException e, HttpServletRequest request) {
        log.warn("变量缺失: {}, uri={}", e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(e.getCode(), e.getMessage());
    }

    /**
     * 参数校验异常 - @Valid失败
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ApiResponse<Void> handleValidationException(Exception e, HttpServletRequest request) {
        String message = "参数校验失败";
        if (e instanceof MethodArgumentNotValidException ex) {
            message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .findFirst()
                .orElse("参数校验失败");
        }
        log.warn("参数校验失败: {}, uri={}", message, request.getRequestURI());
        return ApiResponse.fail(ErrorCode.PARAM_INVALID.getCode(), message);
    }

    /**
     * 缺少必填参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ApiResponse<Void> handleMissingParam(MissingServletRequestParameterException e, HttpServletRequest request) {
        log.warn("缺少参数: {}, uri={}", e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(ErrorCode.PARAM_MISSING.getCode(), "缺少必填参数: " + e.getParameterName());
    }

    /**
     * 非法参数
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ApiResponse<Void> handleIllegalArgument(IllegalArgumentException e, HttpServletRequest request) {
        log.warn("非法参数: {}, uri={}", e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(ErrorCode.PARAM_INVALID.getCode(), e.getMessage());
    }

    /**
     * 非法状态
     */
    @ExceptionHandler(IllegalStateException.class)
    public ApiResponse<Void> handleIllegalState(IllegalStateException e, HttpServletRequest request) {
        log.warn("非法状态: {}, uri={}", e.getMessage(), request.getRequestURI());
        return ApiResponse.fail(ErrorCode.INTERNAL_ERROR.getCode(), e.getMessage());
    }

    /**
     * 404 - 资源未找到（含尾斜杠不匹配场景）
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResponse<Void> handleNoResourceFound(NoResourceFoundException e, HttpServletRequest request) {
        String uri = request.getRequestURI();
        // 浏览器自动请求的 favicon 等静态资源噪音，不记录日志
        if (uri.equals("/favicon.ico")) {
            return ApiResponse.fail(ErrorCode.PARAM_INVALID.getCode(), "请求的资源不存在: " + uri);
        }
        log.warn("资源未找到: uri={}", uri);
        return ApiResponse.fail(ErrorCode.PARAM_INVALID.getCode(), "请求的资源不存在: " + uri);
    }

    /**
     * 未知异常 - 兜底
     */
    @ExceptionHandler(Exception.class)
    public ApiResponse<Void> handleException(Exception e, HttpServletRequest request) {
        log.error("系统异常: uri={}, error={}", request.getRequestURI(), e.getMessage(), e);
        return ApiResponse.fail(ErrorCode.INTERNAL_ERROR.getCode(), "系统繁忙，请稍后重试");
    }
}
