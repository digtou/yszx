package com.yunshu.zhixue.common.exception;

import com.yunshu.zhixue.common.response.ApiResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局异常处理（04 §2.7）。
 *
 * <p>约定：业务异常 → 对应 HTTP 状态码 + 业务码；校验异常 → 400 + 10000 + fieldErrors；
 * JSON 解析失败 → 400 + 10007；未捕获异常 → 500 + 10006 且不暴露内部细节。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：按错误码映射真实 HTTP 状态码 */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> handleBizException(BizException e) {
        ErrorCode errorCode = e.getErrorCode();
        log.warn("业务异常 code={} message={}", errorCode.getCode(), e.getMessage());
        ApiResponse<Void> body;
        if (e.getFieldErrors() != null && !e.getFieldErrors().isEmpty()) {
            body = ApiResponse.failWithFieldErrors(errorCode.getCode(), e.getMessage(), e.getFieldErrors());
        } else if (e.getFileErrors() != null && !e.getFileErrors().isEmpty()) {
            body = ApiResponse.failWithFileErrors(errorCode.getCode(), e.getMessage(), e.getFileErrors());
        } else {
            body = ApiResponse.fail(errorCode.getCode(), e.getMessage());
        }
        return ResponseEntity.status(errorCode.getHttpStatus()).body(body);
    }

    /** @Valid 校验失败（请求体） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        return ResponseEntity.badRequest().body(ApiResponse.failWithFieldErrors(
                ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getDefaultMessage(),
                toFieldErrors(e.getBindingResult().getFieldErrors())));
    }

    /** 表单绑定校验失败 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBindException(BindException e) {
        return ResponseEntity.badRequest().body(ApiResponse.failWithFieldErrors(
                ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getDefaultMessage(),
                toFieldErrors(e.getBindingResult().getFieldErrors())));
    }

    /** 方法参数约束校验失败（@Validated + @RequestParam 等） */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException e) {
        List<ApiResponse.FieldError> fieldErrors = new ArrayList<>();
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            fieldErrors.add(new ApiResponse.FieldError(
                    violation.getPropertyPath().toString(), violation.getMessage()));
        }
        return ResponseEntity.badRequest().body(ApiResponse.failWithFieldErrors(
                ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getDefaultMessage(),
                fieldErrors));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(ApiResponse.failWithFieldErrors(
                ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getDefaultMessage(),
                List.of(new ApiResponse.FieldError(e.getParameterName(), "参数不能为空"))));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(ApiResponse.failWithFieldErrors(
                ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getDefaultMessage(),
                List.of(new ApiResponse.FieldError(e.getName(), "参数类型不正确"))));
    }

    /** JSON 解析失败 / 请求体缺失 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(ApiResponse.fail(
                ErrorCode.BODY_MALFORMED.getCode(), ErrorCode.BODY_MALFORMED.getDefaultMessage()));
    }

    /** 上传体积超过限制 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body(ApiResponse.fail(
                ErrorCode.FILE_INVALID.getCode(), "文件大小超出限制"));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ApiResponse.fail(
                ErrorCode.PARAM_INVALID.getCode(), "请求方法不支持"));
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoHandler(NoHandlerFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(
                ErrorCode.NOT_FOUND.getCode(), ErrorCode.NOT_FOUND.getDefaultMessage()));
    }

    /** 权限不足（@RequirePermission 校验失败） */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.fail(
                ErrorCode.FORBIDDEN.getCode(), ErrorCode.FORBIDDEN.getDefaultMessage()));
    }

    /** 兜底：不返回堆栈、SQL、内部路径（CLAUDE.md §5.12） */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("未捕获异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.fail(
                ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getDefaultMessage()));
    }

    private List<ApiResponse.FieldError> toFieldErrors(List<FieldError> errors) {
        List<ApiResponse.FieldError> fieldErrors = new ArrayList<>(errors.size());
        for (FieldError error : errors) {
            fieldErrors.add(new ApiResponse.FieldError(error.getField(), error.getDefaultMessage()));
        }
        return fieldErrors;
    }
}