package com.yunshu.zhixue.modules.stats.dto;

/**
 * 管理端看板统计卡（04 §5.2 A-D01）。
 *
 * <p>4 张卡：学科数量/题目数量/注册用户/AI面试次数，各带趋势。
 * 趋势口径（已确认）：近 7 天新增量（上海日界，[今天-6, 今天]），
 * 前端格式化为「近 7 天 +N」/「近 7 天 0 新增」。
 */
public record AdminOverviewResponse(
        long subjectCount,
        long subjectTrend,
        long questionCount,
        long questionTrend,
        long userCount,
        long userTrend,
        long interviewCount,
        long interviewTrend
) {
}
