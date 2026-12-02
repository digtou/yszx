package com.yunshu.zhixue.modules.route.dto;

/**
 * P-R03 标记完成后的路线最新进度（04 §4.6）：
 * 供页面同步刷新路线 Tab 与路线头部两处进度（学科卡片不展示进度，D4-24 ⑨）。
 * progress 为 0~100 整数百分比（四舍五入，courseCount=0 时为 0）。
 */
public record RouteProgressResponse(
        long courseCount,
        long completedCourseCount,
        int progress
) {
}
