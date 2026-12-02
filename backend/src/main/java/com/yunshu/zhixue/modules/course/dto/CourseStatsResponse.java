package com.yunshu.zhixue.modules.course.dto;

import java.util.List;

/**
 * 课程库统计卡（04 A-C01）：课程总数/总时长小时/关联学科数（「其他学科」不计入）。
 * 响应附带 subjects 学科字典（sortOrder 升序、仅未删除学科），供页面筛选与表单下拉。
 *
 * @param totalDurationHours 总时长（小时，分钟数除以 60 向下取整）
 * @param subjects           学科字典
 */
public record CourseStatsResponse(
        long courseCount,
        long totalDurationHours,
        long subjectCount,
        List<SubjectItem> subjects
) {

    /** 学科字典项 */
    public record SubjectItem(Long id, String name) {
    }
}
