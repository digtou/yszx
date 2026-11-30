package com.yunshu.zhixue.modules.system.dto;

import java.time.LocalDateTime;

/**
 * 后台用户列表行（04 A-M01）：时间为 Asia/Shanghai 展示值。
 */
public record UserRow(
        Long id,
        String username,
        String mobile,
        String email,
        Long roleId,
        String roleName,
        String roleCode,
        Integer status,
        Integer isBuiltin,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt
) {
}
