package com.fkw.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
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
     * 请求体解析失败（JSON 语法错误 / 非 UTF-8 编码等）：客户端问题，按参数错误返回，
     * 不落 99999 系统异常误导排查方向。
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ApiResponse<Void> handleMessageNotReadable(org.springframework.http.converter.HttpMessageNotReadableException e, HttpServletRequest request) {
        log.warn("请求体解析失败: uri={}, error={}", request.getRequestURI(), e.getMessage());
        return ApiResponse.fail(ErrorCode.PARAM_INVALID.getCode(), "请求体解析失败，请检查 JSON 格式与 UTF-8 编码");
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
     * 客户端断开连接（浏览器刷新/关闭/导航离开/网络中断）导致响应写出失败。
     * 属正常网络行为而非服务端故障：降噪为 DEBUG，且不再向已断开的连接写错误响应。
     */
    @ExceptionHandler(HttpMessageNotWritableException.class)
    public void handleNotWritable(HttpMessageNotWritableException e, HttpServletRequest request) {
        if (isClientDisconnect(e)) {
            log.debug("响应写出时客户端断开连接: uri={}", request.getRequestURI());
            return;
        }
        log.error("响应写出失败: uri={}, error={}", request.getRequestURI(), e.getMessage(), e);
    }

    @ExceptionHandler(ClientAbortException.class)
    public void handleClientAbort(ClientAbortException e, HttpServletRequest request) {
        log.debug("客户端中止连接: uri={}", request.getRequestURI());
    }

    /**
     * 沿异常链判断是否为客户端主动断连（broken pipe / connection reset / 连接中止）。
     */
    private boolean isClientDisconnect(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof ClientAbortException || cur instanceof AsyncRequestNotUsableException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String m = msg.toLowerCase();
                if (m.contains("broken pipe")
                        || m.contains("connection reset")
                        || m.contains("established connection was aborted")
                        || m.contains("中止了一个已建立的连接")
                        || m.contains("软件中止")) {
                    return true;
                }
            }
            cur = cur.getCause();
        }
        return false;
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
