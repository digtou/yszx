package com.yunshu.zhixue.modules.study.dto;

import java.util.List;

/**
 * P-W01 错题统计（04 §4.5）：四张统计卡 + 高频错题 Top3。
 *
 * @param masteryRate 掌握率整数百分比（已掌握 / 总数，总数 0 时为 0）
 * @param top3        错误次数最多的前 3 道**待复习**错题（按 error_count 降序）
 */
public record WrongStatsResponse(
        int total,
        int toReviewCount,
        int masteredCount,
        int masteryRate,
        List<TopItem> top3
) {

    public record TopItem(Long questionId, String content, Integer errorCount) {
    }
}
