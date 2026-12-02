package com.yunshu.zhixue.modules.course.dto;

import java.util.List;

/**
 * 课程候选条目（供学习路线「从课程库添加」分组展示）。
 *
 * @param subjectId       主学科（null=「其他学科」）
 * @param extraSubjectIds 关联学科（course_subject）
 */
public record CourseCandidateItem(
        Long id,
        String name,
        String bvid,
        Integer durationMinutes,
        Long subjectId,
        List<Long> extraSubjectIds
) {
}
