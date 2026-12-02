package com.yunshu.zhixue.modules.route.dto;

import java.util.List;

/**
 * P-R02 路线详情（04 §4.6）：按 id 精确定位，不含播放量（D4-7）。
 * courses 按 sort_order 升序返回，列表顺序即学习顺序。
 */
public record PortalRouteDetailResponse(
        Long id,
        String name,
        Long subjectId,
        String targetEducation,
        String description,
        List<CourseItem> courses
) {

    /** 路线课程项（completed 由 route_course_completion 判定） */
    public record CourseItem(
            Long routeCourseId,
            Long courseId,
            String name,
            String bvid,
            Integer durationMinutes,
            Integer source,
            String coverUrl,
            boolean completed,
            Integer sortOrder
    ) {
    }
}
