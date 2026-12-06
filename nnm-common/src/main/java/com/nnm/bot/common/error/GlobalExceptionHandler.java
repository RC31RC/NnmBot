package com.nnm.bot.common.error;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.constant.CommonErrorCode;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.UndeclaredThrowableException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

/** 将业务、系统和 Spring MVC 错误映射为统一 API 响应。 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 处理业务。
     *
     * @param e 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e) {
        log.warn("业务异常 code={}, message={}", e.getCode(), e.getMessage(), e);
        return ResponseEntity.status(e.getStatus()).body(ApiResponse.error(e.getCode(), e.getMessage()));
    }

    /**
     * 处理系统。
     *
     * @param e 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(SystemException.class)
    public ResponseEntity<ApiResponse<Void>> handleSystem(SystemException e) {
        log.error("系统或基础设施异常 code={}, message={}", e.getCode(), e.getMessage(), e);
        return ResponseEntity.status(e.getStatus()).body(ApiResponse.error(e.getCode(), e.getDescription()));
    }

    /**
     * 处理校验。
     *
     * @param methodArgumentNotValidException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleValidation(MethodArgumentNotValidException methodArgumentNotValidException) {
        return validationResponse("请求体参数校验失败", fieldErrors(methodArgumentNotValidException));
    }

    /**
     * 处理{@code Bind}。
     *
     * @param bindException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBind(BindException bindException) {
        return validationResponse("请求参数绑定失败", fieldErrors(bindException));
    }

    /**
     * 处理{@code Constraint}。
     *
     * @param constraintViolationException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleConstraint(ConstraintViolationException constraintViolationException) {
        String message = constraintViolationException.getConstraintViolations().stream()
            .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
            .collect(Collectors.joining("; "));
        return validationResponse("请求参数校验失败", message);
    }

    /**
     * 处理方法校验。
     *
     * @param handlerMethodValidationException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMethodValidation(HandlerMethodValidationException handlerMethodValidationException) {
        log.warn("控制器方法参数校验失败: {}", handlerMethodValidationException.getMessage());
        return response(CommonErrorCode.PARAM_INVALID);
    }

    /**
     * 处理{@code Missing}参数。
     *
     * @param missingServletRequestParameterException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMissingParameter(MissingServletRequestParameterException missingServletRequestParameterException) {
        String message = "缺少必要参数: " + missingServletRequestParameterException.getParameterName();
        log.warn(message);
        return response(CommonErrorCode.PARAM_INVALID, message);
    }

    /**
     * 处理类型不匹配。
     *
     * @param methodArgumentTypeMismatchException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleTypeMismatch(MethodArgumentTypeMismatchException methodArgumentTypeMismatchException) {
        String message = "参数类型错误: " + methodArgumentTypeMismatchException.getName();
        log.warn("{} value={}", message, methodArgumentTypeMismatchException.getValue());
        return response(CommonErrorCode.PARAM_INVALID, message);
    }

    /**
     * 处理{@code Unreadable}消息。
     *
     * @param httpMessageNotReadableException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleUnreadableMessage(HttpMessageNotReadableException httpMessageNotReadableException) {
        log.warn("请求体无法解析: {}", httpMessageNotReadableException.getMessage());
        return response(CommonErrorCode.PARAM_INVALID, "请求体格式错误");
    }

    /**
     * 将 Web 请求处理中的非法参数异常转换为统一响应。
     *
     * @param illegalArgumentException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException illegalArgumentException) {
        // 参数绑定错误已有独立处理；内部 API 合同异常不能回显为用户输入。
        log.error("内部调用参数约束失败", illegalArgumentException);
        return response(CommonErrorCode.SYSTEM_ERROR);
    }

    /**
     * 处理方法不支持的。
     *
     * @param httpRequestMethodNotSupportedException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMethodNotSupported(HttpRequestMethodNotSupportedException httpRequestMethodNotSupportedException) {
        log.warn("请求方法不支持: {}", httpRequestMethodNotSupportedException.getMethod());
        return response(CommonErrorCode.METHOD_NOT_ALLOWED);
    }

    /**
     * 处理媒体类型不支持的。
     *
     * @param httpMediaTypeNotSupportedException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException httpMediaTypeNotSupportedException) {
        log.warn("请求媒体类型不支持: {}", httpMediaTypeNotSupportedException.getContentType());
        return response(CommonErrorCode.UNSUPPORTED_MEDIA_TYPE);
    }

    /**
     * 处理媒体类型不{@code Acceptable}。
     *
     * @param httpMediaTypeNotAcceptableException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException httpMediaTypeNotAcceptableException) {
        log.warn("请求的响应媒体类型不支持: {}", httpMediaTypeNotAcceptableException.getMessage());
        return response(CommonErrorCode.NOT_ACCEPTABLE);
    }

    /**
     * 处理消息不可写。
     *
     * @param httpMessageNotWritableException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(HttpMessageNotWritableException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleMessageNotWritable(HttpMessageNotWritableException httpMessageNotWritableException) {
        if (isClientDisconnect(httpMessageNotWritableException)) {
            log.debug("客户端已断开连接，停止写回响应: {}", httpMessageNotWritableException.getMessage());
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }
        log.error("响应内容无法序列化", httpMessageNotWritableException);
        return response(CommonErrorCode.SYSTEM_ERROR);
    }

    /**
     * 处理响应状态。
     *
     * @param responseStatusException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException responseStatusException) {
        log.warn("HTTP 状态异常 status={}, reason={}", responseStatusException.getStatusCode(),
            responseStatusException.getReason(), responseStatusException);
        HttpStatus status = HttpStatus.resolve(responseStatusException.getStatusCode().value());
        if (status == null)
            return response(CommonErrorCode.SYSTEM_ERROR);
        CommonErrorCode errorCode = switch (status) {
            case BAD_REQUEST -> CommonErrorCode.PARAM_INVALID;
            case UNAUTHORIZED -> CommonErrorCode.AUTHENTICATION_REQUIRED;
            case FORBIDDEN -> CommonErrorCode.PERMISSION_DENIED;
            case NOT_FOUND -> CommonErrorCode.DATA_NOT_FOUND;
            case METHOD_NOT_ALLOWED -> CommonErrorCode.METHOD_NOT_ALLOWED;
            case NOT_ACCEPTABLE -> CommonErrorCode.NOT_ACCEPTABLE;
            case CONFLICT -> CommonErrorCode.DATA_CONFLICT;
            case CONTENT_TOO_LARGE, PAYLOAD_TOO_LARGE -> CommonErrorCode.FILE_TOO_LARGE;
            case UNSUPPORTED_MEDIA_TYPE -> CommonErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case UNPROCESSABLE_CONTENT, UNPROCESSABLE_ENTITY -> CommonErrorCode.UNPROCESSABLE_ENTITY;
            default -> CommonErrorCode.SYSTEM_ERROR;
        };
        return response(errorCode);
    }

    /**
     * 处理上传大小。
     *
     * @param maxUploadSizeExceededException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleUploadSize(MaxUploadSizeExceededException maxUploadSizeExceededException) {
        log.warn("上传文件超过大小限制: {}", maxUploadSizeExceededException.getMessage());
        return response(CommonErrorCode.FILE_TOO_LARGE);
    }

    /**
     * 处理数据{@code Integrity}。
     *
     * @param dataIntegrityViolationException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleDataIntegrity(DataIntegrityViolationException dataIntegrityViolationException) {
        log.warn("数据库约束冲突", dataIntegrityViolationException);
        return response(CommonErrorCode.DATA_CONFLICT, "数据已存在或关联关系不允许当前操作");
    }

    /**
     * 处理{@code Optimistic}锁。
     *
     * @param optimisticLockingFailureException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleOptimisticLock(OptimisticLockingFailureException optimisticLockingFailureException) {
        log.warn("数据并发修改冲突", optimisticLockingFailureException);
        return response(CommonErrorCode.DATA_CONFLICT, "数据已被其他操作修改，请刷新后重试");
    }

    /**
     * 处理{@code No}资源。
     *
     * @param noResourceFoundException 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException noResourceFoundException) {
        log.warn("接口或资源不存在: {}", noResourceFoundException.getResourcePath());
        return response(CommonErrorCode.DATA_NOT_FOUND, "接口不存在");
    }

    /**
     * 客户端提前断开连接后，异步响应继续写回会触发该异常。 此时响应通道已经不可用，不再按服务器故障记录错误堆栈。
     */
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public ResponseEntity<ApiResponse<Void>>
        handleClientDisconnect(AsyncRequestNotUsableException asyncRequestNotUsableException) {
        log.debug("客户端已断开连接，停止写回响应: {}", asyncRequestNotUsableException.getMessage());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    /**
     * 处理{@code Wrapped}。
     *
     * @param exception 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler({CompletionException.class, ExecutionException.class, UndeclaredThrowableException.class})
    public ResponseEntity<ApiResponse<Void>> handleWrapped(Throwable exception) {
        Throwable cause = ExceptionCause.unwrap(exception);
        if (isClientDisconnect(cause)) {
            log.debug("客户端已断开连接，停止写回响应: {}", cause.getMessage());
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }
        if (cause instanceof BusinessException businessException) {
            return handleBusiness(businessException);
        }
        if (cause instanceof SystemException systemException) {
            return handleSystem(systemException);
        }
        if (cause instanceof Exception checkedException) {
            return handleGeneral(checkedException);
        }
        log.error("未处理的系统异常", cause);
        return response(CommonErrorCode.SYSTEM_ERROR);
    }

    /**
     * 处理{@code General}。
     *
     * @param e 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneral(Exception e) {
        if (isClientDisconnect(e)) {
            log.debug("客户端已断开连接，停止写回响应: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }
        log.error("未处理的系统异常", e);
        return response(CommonErrorCode.SYSTEM_ERROR);
    }

    /**
     * 将校验错误归并为稳定的 HTTP 响应，并保留可对外展示的字段信息。
     *
     * @param logMessage 日志消息
     * @param message 消息
     * @return 本次操作的响应状态
     */
    private ResponseEntity<ApiResponse<Void>> validationResponse(String logMessage, String message) {
        String detail = CharSequenceUtil.isBlank(message) ? CommonErrorCode.PARAM_INVALID.getMessage() : message;
        log.warn("{}: {}", logMessage, detail);
        return response(CommonErrorCode.PARAM_INVALID, detail);
    }

    /**
     * 返回字段错误集合。
     *
     * @param e 触发本次处理的异常或失败原因
     * @return 字段错误集合文本
     */
    private String fieldErrors(BindException e) {
        return e.getBindingResult().getFieldErrors().stream().map(this::formatFieldError)
            .collect(Collectors.joining("; "));
    }

    /**
     * 格式化可公开的字段校验提示。
     *
     * @param error 触发本次处理的异常或失败原因
     * @return 字段错误文本
     */
    private String formatFieldError(FieldError error) {
        return error.getField() + ": " + error.getDefaultMessage();
    }

    /**
     * 提供本次调用形成的响应。
     *
     * @param errorCode 错误码
     * @return 本次调用形成的响应
     */
    private ResponseEntity<ApiResponse<Void>> response(CommonErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.error(errorCode));
    }

    /**
     * 提供本次调用形成的响应。
     *
     * @param errorCode 错误码
     * @param message 消息
     * @return 本次调用形成的响应
     */
    private ResponseEntity<ApiResponse<Void>> response(CommonErrorCode errorCode, String message) {
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.error(errorCode.getCode(), message));
    }

    /**
     * 检查异常链是否由 HTTP 客户端提前断开引起。
     *
     * @param exception 触发本次处理的异常或失败原因
     * @return 检查通过时返回 true
     */
    private static boolean isClientDisconnect(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String className = current.getClass().getName();
            String message = current.getMessage();
            String normalizedMessage = message == null ? "" : message.toLowerCase();
            if (current instanceof AsyncRequestNotUsableException || className.endsWith("ClientAbortException")
                || normalizedMessage.contains("broken pipe") || normalizedMessage.contains("connection reset by peer")
                || normalizedMessage.contains("客户端已断开")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
