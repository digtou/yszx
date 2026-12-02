package com.yunshu.zhixue.modules.stats.dto;

/**
 * 学员学习统计（04 A-U01/A-U06 注 2 口径，批量聚合 DTO）。
 *
 * <p>无数据一律如实返回 0，不用演示数据填充。
 * `accuracyRate` 为整数百分比（0~100，无作答记 0）。
 *
 * @param studyDays     学习天数（practice_record 按 Asia/Shanghai 日界去重，累计非连续）
 * @param practiceCount 刷题总数（practice_record 计数）
 * @param accuracyRate  正确率（ROUND(SUM(is_correct)/COUNT(*)*100)）
 * @param courseCount   已学课程数（route_course_completion 计数）
 * @param interviewCount 面试次数（interview_record 计数）
 */
public record StudentStats(
        Long studentId,
        long studyDays,
        long practiceCount,
        int accuracyRate,
        long courseCount,
        long interviewCount
) {

    /** 无任何明细时的全零统计 */
    public static StudentStats zero(Long studentId) {
        return new StudentStats(studentId, 0, 0, 0, 0, 0);
    }
}
