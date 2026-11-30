package com.yunshu.zhixue.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新增角色入参（04 A-L02）：编码唯一，权限另行授权。
 */
public record RoleCreateRequest(

        @NotBlank(message = "角色名称不能为空")
        @Size(max = 50, message = "角色名称长度不能超过 50")
        String name,

        @NotBlank(message = "角色编码不能为空")
        @Pattern(regexp = "^[a-z][a-z0-9_]{1,49}$", message = "角色编码须为小写字母/数字/下划线，2~50 位")
        String code,

        @Size(max = 255, message = "角色描述长度不能超过 255")
        String description
) {
}
