package com.yunshu.zhixue.modules.stats.dto;

/**
 * 首页平台数据（04 P-H01，公开）。
 *
 * @param goodRate 好评率（历史 AI 面试 overall_score>=8 占比，D4-3，整数百分比；
 *                 无面试记录记 0）
 */
public record PlatformStatsResponse(
        long studentCount,
        long questionCount,
        long interviewCount,
        int goodRate
) {
}
