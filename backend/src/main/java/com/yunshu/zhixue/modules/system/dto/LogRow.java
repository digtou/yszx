package com.yunshu.zhixue.modules.system.dto;

import java.time.LocalDateTime;

/**
 * 操作日志行（04 A-G01/A-G02）：时间为 Asia/Shanghai 展示值。
 */
public record LogRow(
        Long id,
        String username,
        String action,
        String targetType,
        String targetName,
        String ip,
        LocalDateTime createdAt
) {
}
