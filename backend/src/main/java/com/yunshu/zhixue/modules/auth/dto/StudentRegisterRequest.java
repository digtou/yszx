package com.yunshu.zhixue.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 学员注册入参（04 P-A02，公开）。确认密码由前端本地校验，不入参。
 *
 * @param password 6~20 位（需求 §3.2）
 */
public record StudentRegisterRequest(

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String mobile,

        @NotBlank(message = "验证码不能为空")
        String code,

        @NotBlank(message = "密码不能为空")
        @Size(min = 6, max = 20, message = "密码长度须为 6~20 位")
        String password
) {
}
