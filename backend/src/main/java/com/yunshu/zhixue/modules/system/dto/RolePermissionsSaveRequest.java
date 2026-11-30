package com.yunshu.zhixue.modules.system.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 保存角色权限入参（04 A-L05）：全量覆盖，传叶子权限 id 数组（33 项内）。
 */
public record RolePermissionsSaveRequest(

        @NotNull(message = "权限列表不能为空")
        List<Long> permissionIds
) {
}
