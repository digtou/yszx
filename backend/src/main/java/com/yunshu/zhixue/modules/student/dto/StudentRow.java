package com.yunshu.zhixue.modules.student.dto;

import java.time.LocalDateTime;

/**
 * 学员列表行（04 A-U01）。
 *
 * <p>`mobile` 为完整 11 位手机号（管理端不脱敏，注 1）；
 * `studyDays`/`practiceCount`/`interviewCount` 按当前页学员批量聚合（注 2）；
 * 时间字段出参已转 Asia/Shanghai 展示值（04 §2.11）。
 *
 * @param status 1 已启用 / 0 已禁用
 */
public record StudentRow(
        Long id,
        String nickname,
        String avatar,
        String mobile,
        LocalDateTime createdAt,
        LocalDateTime lastLoginAt,
        Integer status,
        long studyDays,
        long practiceCount,
        long interviewCount
) {
}
