package com.yunshu.zhixue.modules.student.dto;

/**
 * 学员个人信息（04 P-M01）。
 *
 * @param mobile 完整 11 位手机号在管理端（A-U01 注 1），学员端按 P-M01 脱敏（138****1234，只读）
 * @param stats  practiceCount/interviewCount/wrongQuestionCount 均只计未删除明细，无数据记 0
 * @param study  totalDays = 累计去重学习天数（上海日界，非连续）；accuracyRate 整数百分比
 */
public record PortalProfileResponse(
        Long id,
        String nickname,
        String mobile,
        String email,
        Integer gender,
        Long preferredSubjectId,
        String avatar,
        boolean guideFinished,
        Stats stats,
        Study study
) {

    public record Stats(long practiceCount, long interviewCount, long wrongQuestionCount) {
    }

    public record Study(long totalDays, int accuracyRate) {
    }
}
