package com.yunshu.zhixue.common.exception;

import com.yunshu.zhixue.common.response.ApiResponse;
import lombok.Getter;

import java.util.List;

/**
 * 业务异常：携带业务码与用户可读文案。
 *
 * <p>由全局异常处理器统一转换为对应 HTTP 状态码 + 统一响应体（04 §2.7）；
 * 不得携带堆栈、SQL、内部路径等敏感信息（CLAUDE.md §5.12）。
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;
    /** 参数校验失败明细（10000 时可选） */
    private final transient List<ApiResponse.FieldError> fieldErrors;
    /** 导入行级错误明细（30005 时可选） */
    private final transient List<ApiResponse.FileError> fileErrors;

    public BizException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage(), null, null);
    }

    public BizException(ErrorCode errorCode, String message) {
        this(errorCode, message, null, null);
    }

    public BizException(ErrorCode errorCode, String message,
                        List<ApiResponse.FieldError> fieldErrors,
                        List<ApiResponse.FileError> fileErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors;
        this.fileErrors = fileErrors;
    }

    public static BizException of(ErrorCode errorCode) {
        return new BizException(errorCode);
    }

    public static BizException of(ErrorCode errorCode, String message) {
        return new BizException(errorCode, message);
    }

    public static BizException fieldErrors(List<ApiResponse.FieldError> fieldErrors) {
        return new BizException(ErrorCode.PARAM_INVALID, ErrorCode.PARAM_INVALID.getDefaultMessage(),
                fieldErrors, null);
    }

    public static BizException fileErrors(List<ApiResponse.FileError> fileErrors) {
        return new BizException(ErrorCode.IMPORT_INVALID, ErrorCode.IMPORT_INVALID.getDefaultMessage(),
                null, fileErrors);
    }
}