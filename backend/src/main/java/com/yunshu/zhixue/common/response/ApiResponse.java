package com.yunshu.zhixue.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;

/**
 * 统一响应体（04 §2.3 D4-1 方案 A）。
 *
 * <p>成功：HTTP 2xx + {@code code:0}；失败：真实 HTTP 状态码 + 5 位业务码。
 * 绝不出现「HTTP 200 + 业务失败」或「HTTP 5xx + 业务成功」（api-rules §4.5）。
 *
 * @param <T> 业务数据类型
 */
@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    /** 业务码：0 表示成功，其余见 04 附录 B */
    private final int code;
    private final String message;
    private final T data;
    /** 参数校验失败时的字段级错误（仅 10000 返回） */
    private final java.util.List<FieldError> fieldErrors;
    /** 批量导入专用行级错误（仅 30005 返回） */
    private final java.util.List<FileError> fileErrors;

    private ApiResponse(int code, String message, T data,
                        java.util.List<FieldError> fieldErrors,
                        java.util.List<FileError> fileErrors) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.fieldErrors = fieldErrors;
        this.fileErrors = fileErrors;
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data, null, null);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "ok", null, null, null);
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null, null, null);
    }

    public static <T> ApiResponse<T> failWithFieldErrors(int code, String message,
                                                        java.util.List<FieldError> fieldErrors) {
        return new ApiResponse<>(code, message, null, fieldErrors, null);
    }

    public static <T> ApiResponse<T> failWithFileErrors(int code, String message,
                                                       java.util.List<FileError> fileErrors) {
        return new ApiResponse<>(code, message, null, null, fileErrors);
    }

    /** 参数校验失败明细（04 §2.6） */
    public record FieldError(String field, String reason) {
    }

    /** 导入行级错误明细（04 §2.3，业务码 30005） */
    public record FileError(Integer row, String field, String reason) {
    }
}