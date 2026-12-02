package com.yunshu.zhixue.modules.route.dto;

import jakarta.validation.constraints.NotNull;

/**
 * P-R03 标记课程完成入参：courseId 须与路径 {id}（route_course.id）指向的课程一致，
 * 否则 10004（04 §4.6）。
 */
public record RouteCompleteRequest(
        @NotNull(message = "courseId 不能为空")
        Long courseId
) {
}
