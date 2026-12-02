package com.yunshu.zhixue.modules.route.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * P-R01 学科与路线列表节点（04 §4.6，D4-24 学科节点数组）。
 *
 * <p>学科级统计按该学科全部启用路线课程去重合并（同一课程跨路线只计一次）；
 * 前端学科卡片只渲染 routeCount（R11 ①），学科级进度字段保留不渲染（R11 ④）。
 * progress 为 0~100 整数百分比（四舍五入）。
 */
public record RouteSubjectNodeResponse(
        Long subjectId,
        String subjectName,
        String subjectIcon,
        long routeCount,
        long courseCount,
        long completedCourseCount,
        int progress,
        List<RouteBrief> routes
) {

    /**
     * 启用路线摘要：按 lastCompletedAt 倒序（null 视为最早排最后）→ id 升序，
     * 前端以 routes[0] 为默认选中路线（智能默认 = 最近学习优先）。
     */
    public record RouteBrief(
            Long id,
            String name,
            String targetEducation,
            String description,
            long courseCount,
            long completedCourseCount,
            int progress,
            LocalDateTime lastCompletedAt
    ) {
    }
}
