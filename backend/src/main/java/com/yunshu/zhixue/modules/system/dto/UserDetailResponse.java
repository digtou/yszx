package com.yunshu.zhixue.modules.system.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台用户详情（04 A-M08）：含最近 10 条本人执行的操作与头像（取自系统设置默认头像）。
 */
public record UserDetailResponse(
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
        LocalDateTime createdAt,
        String avatarUrl,
        List<RecentLog> recentLogs
) {
    /** 最近操作（operation_log 按 user_id 倒序取前 10） */
    public record RecentLog(
            Long id,
            String action,
            String targetType,
            String targetName,
            LocalDateTime createdAt
    ) {
    }
}
