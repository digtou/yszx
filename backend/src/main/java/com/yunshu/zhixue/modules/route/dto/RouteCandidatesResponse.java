package com.yunshu.zhixue.modules.route.dto;

import java.util.List;

/**
 * 路线候选课程（04 A-R11，「从课程库添加」弹窗数据源，不分页）。
 *
 * <p>分组：「本学科课程」= 宽口径命中路线学科（主学科或关联学科）；
 * 「其他学科课程」按主学科归组（主学科为空归入 subjectId=null 的「其他学科」兜底组）。
 * `mainSubject` 标出路线学科所在组，前端置前。
 */
public record RouteCandidatesResponse(Long routeId, List<Group> groups) {

    /** 候选课程分组 */
    public record Group(
            Long subjectId,
            String subjectName,
            boolean mainSubject,
            List<Candidate> courses
    ) {
    }

    /** 候选课程项 */
    public record Candidate(
            Long courseId,
            String name,
            String bvid,
            Integer durationMinutes,
            boolean added
    ) {
    }
}
