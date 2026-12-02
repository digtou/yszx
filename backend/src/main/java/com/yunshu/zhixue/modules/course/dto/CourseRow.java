package com.yunshu.zhixue.modules.course.dto;

import java.util.List;

/**
 * 课程列表行（04 A-C02）。
 *
 * <p>主学科为空的课程 `subjectId` 为 null（全局 non_null 序列化下键被省略，前端以 ?? null 兜底）；
 * `subjects` 第一项为主学科，其余为 course_subject 关联学科；均为空 = 「其他学科」。
 *
 * @param source 1 B站 / 2 其他
 */
public record CourseRow(
        Long id,
        String name,
        String coverUrl,
        Integer durationMinutes,
        String bvid,
        Integer source,
        String link,
        Long subjectId,
        List<SubjectRef> subjects
) {

    /** 学科引用项 */
    public record SubjectRef(Long id, String name) {
    }
}
