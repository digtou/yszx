package com.yunshu.zhixue.modules.stats.dto;

import java.util.List;

/**
 * 首页学习概览（04 P-H03，登录）。
 *
 * @param weekTrend 近 7 天（上海日界）练习数，含 0 值日期，按日期升序；
 *                  `date` 形如 `yyyy-MM-dd`
 * @param guideFinished 新手引导是否已完成（student.guide_finished，用于 3 步引导展示）
 */
public record LearningOverviewResponse(
        LearningStats learningStats,
        List<WeekTrendItem> weekTrend,
        int todayCount,
        boolean guideFinished
) {

    /**
     * 学习统计徽章。
     *
     * @param consecutiveDays 连续学习天数（上海日界连续有练习的天数；
     *                        今日未练但昨日有练时计至昨日，不因当天未开始而中断）
     * @param accuracyRate    正确率（整数百分比，无作答记 0）
     */
    public record LearningStats(long consecutiveDays, int accuracyRate, long totalPracticeCount) {
    }

    /** 单日练习数 */
    public record WeekTrendItem(String date, long count) {
    }
}
