package com.yunshu.zhixue.common.exception;

import lombok.Getter;

/**
 * 业务错误码（04 附录 B）。
 *
 * <p>5 位数字，首位标识归属：1 通用 / 2 学员端 / 3 管理端。
 * HTTP 状态码与业务码一一对应，避免「200 + 业务失败」。
 */
@Getter
public enum ErrorCode {

    // ---------- 通用 1xxxx ----------
    PARAM_INVALID(10000, 400, "参数校验失败"),
    UNAUTHORIZED(10001, 401, "未认证或凭证失效"),
    FORBIDDEN(10002, 403, "无权限"),
    NOT_FOUND(10003, 404, "资源不存在"),
    CONFLICT(10004, 409, "资源冲突"),
    RATE_LIMITED(10005, 429, "操作过于频繁，请稍后再试"),
    INTERNAL_ERROR(10006, 500, "服务器内部错误"),
    BODY_MALFORMED(10007, 400, "请求体格式错误"),
    FILE_INVALID(10008, 400, "文件类型或大小不符"),

    // ---------- 学员端 2xxxx ----------
    CONTACT_OCCUPIED(20001, 409, "联系方式已被占用"),
    SMS_CODE_INVALID(20002, 400, "验证码错误或已失效"),
    ACCOUNT_OR_PASSWORD_INVALID(20003, 400, "账号或密码错误"),
    ACCOUNT_LOCKED(20004, 423, "账号已锁定，请稍后重试"),
    STUDENT_DISABLED(20005, 403, "账号已禁用"),
    SMS_DAILY_LIMIT(20006, 429, "今日获取次数已达上限"),
    INTERVIEW_QUOTA_EXHAUSTED(20007, 429, "今日 AI 面试次数已用尽"),
    INTERVIEW_SESSION_MISSING(20008, 404, "面试会话不存在或已过期"),
    QUESTION_POOL_INSUFFICIENT(20009, 409, "可出题数量不足"),
    AI_SERVICE_UNAVAILABLE(20010, 503, "AI 服务暂不可用"),
    WRONG_QUESTION_MISSING(20011, 404, "错题目标不存在"),

    // ---------- 管理端 3xxxx ----------
    NAME_DUPLICATED(30001, 409, "名称/用户名/编码已存在"),
    MOBILE_DUPLICATED(30002, 409, "手机号已存在"),
    ROLE_IN_USE(30003, 409, "角色下有用户不可删除"),
    BUILTIN_PROTECTED(30004, 409, "内置账号、超管角色或当前登录账号不可操作"),
    IMPORT_INVALID(30005, 400, "导入校验失败"),
    STATUS_TRANSITION_DENIED(30006, 409, "状态流转不允许"),
    REFERENCED_NOT_DELETABLE(30007, 409, "存在关联内容不可删除"),
    PERMISSION_SAVE_FAILED(30008, 400, "权限保存失败"),
    ADMIN_CREDENTIAL_INVALID(30009, 400, "后台账号或密码错误"),
    ADMIN_LOCKED(30010, 423, "后台账号已临时锁定"),
    ADMIN_DISABLED(30011, 403, "后台账号已禁用");

    private final int code;
    private final int httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, int httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }
}