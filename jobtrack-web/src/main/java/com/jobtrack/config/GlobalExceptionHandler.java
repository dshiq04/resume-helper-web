package com.jobtrack.config;

import com.jobtrack.common.api.Result;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.i18n.ErrorMessage;
import com.jobtrack.system.i18n.MessageUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：所有错误都转换为统一的 {@link Result} 响应体，
 * HTTP 状态码与 Result.code 保持一致。
 *
 * <p>返回消息按请求头 Accept-Language（前端界面语言）翻译：
 * 无对应翻译或语言不受支持时回退中文原文。</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException exception, HttpServletRequest request,
                                       HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        if (exception.getStatus() >= 500
                && !ErrorCodes.MAINTENANCE.equalsIgnoreCase(exception.getCode())) {
            // 通过日志框架输出异常堆栈（受日志级别与脱敏配置控制），不再 printStackTrace。
            log.error("业务异常 {} {}: status={}, code={}, message={}",
                    request.getMethod(), request.getRequestURI(), exception.getStatus(),
                    exception.getCode(), exception.getMessage(), exception);
        } else {
            // 参数、登录、维护等正常业务错误按 WARN 记录，便于排查但不刷错误堆栈。
            log.warn("请求失败 {} {}: status={}, code={}, message={}",
                    request.getMethod(), request.getRequestURI(), exception.getStatus(),
                    exception.getCode(), exception.getMessage());
        }
        response.setStatus(exception.getStatus());
        // 错误码转大写常量键查翻译，未命中时回退异常携带的中文原文。
        return Result.error(exception.getStatus(), exception.getCode(),
                MessageUtils.get(ErrorMessage.of(exception.getCode()), exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidation(MethodArgumentNotValidException exception,
                                         HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        FieldError fieldError = exception.getBindingResult().getFieldError();
        // 按校验注解类型映射到通用校验键；简体中文回退注解上的具体文案。
        String message = fieldError == null
                ? MessageUtils.get(ErrorMessage.INVALID_PARAMS, "请求参数不正确")
                : MessageUtils.get(validationKey(fieldError.getCode()), fieldError.getDefaultMessage());
        log.warn("参数校验失败 {} {}: field={}, message={}",
                request.getMethod(), request.getRequestURI(),
                fieldError == null ? "-" : fieldError.getField(), message);
        return badRequest(response, message);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraint(ConstraintViolationException exception,
                                         HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        String message = exception.getConstraintViolations().stream()
                .findFirst()
                .map(violation -> {
                    String annotation = violation.getConstraintDescriptor() == null
                            ? null : violation.getConstraintDescriptor()
                                    .getAnnotation().annotationType().getSimpleName();
                    return MessageUtils.get(validationKey(annotation), violation.getMessage());
                })
                .orElse(MessageUtils.get(ErrorMessage.INVALID_PARAMS, "请求参数不正确"));
        log.warn("参数校验失败 {} {}: message={}",
                request.getMethod(), request.getRequestURI(), message);
        return badRequest(response, message);
    }

    /** 校验注解类型 → 通用校验消息键。 */
    private String validationKey(String constraintCode) {
        return switch (constraintCode == null ? "" : constraintCode) {
            case "NotBlank", "NotNull" -> ErrorMessage.VALIDATION_REQUIRED;
            case "Size" -> ErrorMessage.VALIDATION_LENGTH;
            case "Pattern", "Email" -> ErrorMessage.VALIDATION_FORMAT;
            case "Positive", "PositiveOrZero", "Min", "Max", "Digits" -> ErrorMessage.VALIDATION_VALUE;
            default -> ErrorMessage.INVALID_PARAMS;
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException exception,
                                         HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("请求体解析失败 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        return badRequest(response, MessageUtils.get(ErrorMessage.REQUEST_BODY_INVALID, "请求体格式不正确"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParameter(MissingServletRequestParameterException exception,
                                               HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("缺少请求参数 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getParameterName());
        return badRequest(response, MessageUtils.get(ErrorMessage.MISSING_PARAMETER, "缺少参数")
                + ": " + exception.getParameterName());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public Result<Void> handleMissingPart(MissingServletRequestPartException exception,
                                          HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("缺少请求部件 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getRequestPartName());
        return badRequest(response, MessageUtils.get(ErrorMessage.MISSING_PARAMETER, "缺少参数")
                + ": " + exception.getRequestPartName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException exception,
                                           HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("参数类型不匹配 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getName());
        return badRequest(response, MessageUtils.get(ErrorMessage.INVALID_PARAMETER, "参数格式不正确")
                + ": " + exception.getName());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUploadSize(MaxUploadSizeExceededException exception,
                                         HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("上传文件过大 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
        return Result.error(HttpStatus.PAYLOAD_TOO_LARGE.value(),
                MessageUtils.get(ErrorMessage.UPLOAD_TOO_LARGE, "上传文件过大"));
    }

    /**
     * 非 multipart 请求访问文件上传接口（如向导入接口提交 JSON）或 multipart 解析失败。
     * 属于客户端请求格式问题，统一映射为 400，避免落成 500。
     */
    @ExceptionHandler(MultipartException.class)
    public Result<Void> handleMultipart(MultipartException exception,
                                        HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("无效的 multipart 请求 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        return badRequest(response,
                MessageUtils.get(ErrorMessage.INVALID_MULTIPART, "请使用 multipart/form-data 上传文件"));
    }

    /** 请求体 Content-Type 不被接口支持（例如只接受 multipart 或 JSON 的接口传了其他类型）。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public Result<Void> handleMediaType(HttpMediaTypeNotSupportedException exception,
                                        HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("请求内容类型不支持 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        response.setStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value());
        return Result.error(HttpStatus.UNSUPPORTED_MEDIA_TYPE.value(),
                MessageUtils.get(ErrorMessage.UNSUPPORTED_MEDIA_TYPE, "不支持的请求内容类型"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethod(HttpRequestMethodNotSupportedException exception,
                                     HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("请求方法不支持 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        response.setStatus(HttpStatus.METHOD_NOT_ALLOWED.value());
        return Result.error(HttpStatus.METHOD_NOT_ALLOWED.value(),
                MessageUtils.get(ErrorMessage.METHOD_NOT_ALLOWED, "不支持的请求方法"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNotFound(NoResourceFoundException exception,
                                       HttpServletRequest request, HttpServletResponse response) {
        if (abortIfCommitted(request, response, exception)) {
            return null;
        }
        log.warn("资源不存在 {} {}: {}", request.getMethod(), request.getRequestURI(),
                exception.getMessage());
        response.setStatus(HttpStatus.NOT_FOUND.value());
        return Result.error(HttpStatus.NOT_FOUND.value(),
                MessageUtils.get(ErrorMessage.RESOURCE_NOT_FOUND, "请求的资源不存在"));
    }

    /**
     * 客户端在响应写出阶段断开（取消下载、关闭 PDF 预览、网络中断等）。
     * 此时响应已提交，不能再写 JSON 错误体，否则会触发二次异常。
     */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleAsyncRequestNotUsable(AsyncRequestNotUsableException exception) {
        log.debug("客户端已断开，忽略响应写入失败: {}", exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnexpected(Exception exception, HttpServletRequest request,
                                         HttpServletResponse response) {
        if (response.isCommitted()) {
            // 响应已提交（如文件下载中途失败），无法再返回错误响应体。
            log.warn("响应已提交，无法返回错误响应 {} {}: {}", request.getMethod(),
                    request.getRequestURI(), exception.getMessage());
            return null;
        }
        // 通过日志框架输出完整堆栈，避免 printStackTrace 绕过日志级别与脱敏配置。
        log.error("未处理的异常 {} {}", request.getMethod(), request.getRequestURI(), exception);
        response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
        return Result.error(HttpStatus.INTERNAL_SERVER_ERROR.value(),
                MessageUtils.get(ErrorMessage.SERVER_ERROR, "服务器开小差了，请稍后再试"));
    }

    /**
     * 响应已提交时无法再写入统一的 JSON 错误体，仅记录 WARN 并让处理方法直接返回，
     * 避免在 SSE / 文件下载等场景产生二次异常与 ERROR 堆栈。
     */
    private boolean abortIfCommitted(HttpServletRequest request, HttpServletResponse response,
                                     Exception exception) {
        if (!response.isCommitted()) {
            return false;
        }
        log.warn("响应已提交，忽略错误响应 {} {}: {}",
                request.getMethod(), request.getRequestURI(), exception.getMessage());
        return true;
    }

    private Result<Void> badRequest(HttpServletResponse response, String message) {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        return Result.error(HttpStatus.BAD_REQUEST.value(), message);
    }
}
