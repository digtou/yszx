package com.yunshu.zhixue.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 学员密码登录入参（04 P-A03，公开）。
 *
 * @param account 手机号或邮箱（不支持昵称登录——nickname 无唯一约束）
 */
public record StudentPasswordLoginRequest(

        @NotBlank(message = "账号不能为空")
        String account,

        @NotBlank(message = "密码不能为空")
        String password
) {
}
