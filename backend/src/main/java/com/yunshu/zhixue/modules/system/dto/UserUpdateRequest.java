package com.yunshu.zhixue.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 编辑后台用户入参（04 A-M03）：内置账号角色只读；newPassword 留空不改密；
 * status 不可把当前登录账号置为禁用。
 */
public record UserUpdateRequest(

        @NotBlank(message = "用户名不能为空")
        @Size(max = 50, message = "用户名长度不能超过 50")
        String username,

        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String mobile,

        @Size(max = 100, message = "邮箱长度不能超过 100")
        String email,

        @NotNull(message = "角色不能为空")
        Long roleId,

        @Size(min = 6, max = 20, message = "新密码长度须为 6~20 位")
        String newPassword,

        @NotNull(message = "状态不能为空")
        @jakarta.validation.constraints.Min(value = 0, message = "状态取值 0 或 1")
        @jakarta.validation.constraints.Max(value = 1, message = "状态取值 0 或 1")
        Integer status
) {
}
