package com.yunshu.zhixue.modules.route.dto;

import java.util.List;

/**
 * 学习路线详情（04 A-R06）：在 A-R01 单卡字段基础上追加 courses（扁平有序数组）。
 * 序号由前端按数组下标生成；无课程时 courses 为空数组。
 */
public record RouteDetailResponse(
        Long id,
        String name,
        String icon,
        Long subjectId,
        String subjectName,
        String subjectIcon,
        String targetEducation,
        String description,
        Integer status,
        String statusLabel,
        long courseCount,
        long totalDurationMinutes,
        List<RouteCardResponse.CoursePreviewItem> coursePreview,
        List<CourseItem> courses
) {

    /** 路线课程项（按 sort_order 升序、course_id 升序兜底） */
    public record CourseItem(Long courseId, String name, String bvid, Integer durationMinutes, Integer sortOrder) {
    }
}
