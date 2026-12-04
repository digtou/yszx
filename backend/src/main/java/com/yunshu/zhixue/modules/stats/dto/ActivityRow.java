package com.yunshu.zhixue.modules.stats.dto;

import java.time.LocalDateTime;

/**
 * 看板最近活动行（04 §5.2 A-D04）：来自 operation_log 最新在前，不缓存。
 * 时间为 Asia/Shanghai 展示值（04 §2.11）。
 */
public record ActivityRow(
        Long id,
        String username,
        String action,
        String targetType,
        String targetName,
        LocalDateTime createdAt
) {
}
