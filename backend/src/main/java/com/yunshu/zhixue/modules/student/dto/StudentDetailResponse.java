package com.yunshu.zhixue.modules.student.dto;

import java.time.LocalDateTime;

/**
 * 学员详情 + 学习统计（04 A-U06）。
 *
 * <p>`email` 可为空（null）；`accuracyRate` 为整数百分比（无作答记 0）；
 * `courseCount` = 已学课程数（route_course_completion 计数）；
 * 时间字段出参已转 Asia/Shanghai 展示值（04 §2.11）。
 *
 * @param status 1 已启用 / 0 已禁用
 * @param gender 0 保密 / 1 男 / 2 女
 */
public record StudentDetailResponse(
        Long id,
        String nickname,
        String avatar,
        String mobile,
        String email,
        Integer gender,
        LocalDateTime createdAt,
        LocalDateTime lastLoginAt,
        Integer status,
        long studyDays,
        long courseCount,
        long practiceCount,
        int accuracyRate,
        long interviewCount
) {
}
