package com.yunshu.zhixue.modules.route.dto;

/**
 * 路线添加课程结果（04 A-R07）：已在路线中的课程幂等跳过。
 */
public record RouteAddCoursesResponse(int addedCount, int skippedCount) {
}
