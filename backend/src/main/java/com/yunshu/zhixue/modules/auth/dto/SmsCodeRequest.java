package com.yunshu.zhixue.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 发送短信验证码入参（04 P-A01，公开）。
 *
 * @param type register / login / reset（register 校验未注册、reset 校验已注册、login 不校验注册态）
 */
public record SmsCodeRequest(

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String mobile,

        @NotNull(message = "验证码用途不能为空")
        SmsType type
) {
}
