package com.yunshu.zhixue.modules.auth.dto;

/**
 * 短信验证码用途（04 P-A01）：注册 / 登录 / 找回密码。
 * Redis 键为 {@code sms:code:{type}:{mobile}}，type 取枚举名小写形式即枚举名本身。
 */
public enum SmsType {
    register, login, reset
}
