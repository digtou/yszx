package com.yunshu.zhixue.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 学员验证码登录入参（04 P-A04，公开）：先校验验证码再查账号（防手机号探测）。
 */
public record StudentSmsLoginRequest(

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String mobile,

        @NotBlank(message = "验证码不能为空")
        String code
) {
}
