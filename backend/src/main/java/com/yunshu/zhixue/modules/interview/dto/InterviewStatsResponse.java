package com.yunshu.zhixue.modules.interview.dto;

import java.math.BigDecimal;

/**
 * P-I08 面试统计（04 §4.7：记录页顶部四张统计卡）。
 *
 * @param interviewTotal 面试总次数
 * @param avgScore       平均分（0.0~10.0，无记录为 0）
 * @param maxScore       最高分（0.0~10.0，无记录为 0）
 * @param totalDuration  累计时长（秒）
 */
public record InterviewStatsResponse(
        long interviewTotal,
        BigDecimal avgScore,
        BigDecimal maxScore,
        long totalDuration
) {
}
