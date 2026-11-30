package com.yunshu.zhixue.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 后台登录入参（04 A-A01）：账号为用户名或手机号。
 */
public record AdminLoginRequest(

        @NotBlank(message = "账号不能为空")
        @Size(max = 50, message = "账号长度不能超过 50")
        String account,

        @NotBlank(message = "密码不能为空")
        @Size(max = 20, message = "密码长度不能超过 20")
        String password
) {
}
