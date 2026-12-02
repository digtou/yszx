package com.yunshu.zhixue.modules.course.dto;

import java.util.List;

/**
 * 课程导入行（校验通过后的归一化结果，预览暂存 Redis，确认时按行落库）。
 *
 * @param row              Excel 物理行号（表头第 1 行，数据自第 2 行起）
 * @param bvid             BV 号（可空；非空时作为匹配键）
 * @param source           1 B站 / 2 其他
 * @param subjectId        主学科（null=「其他学科」兜底）
 * @param extraSubjectIds  关联学科（course_subject）
 */
public record CourseImportLine(
        int row,
        String name,
        String bvid,
        Integer durationMinutes,
        Integer source,
        String coverUrl,
        String link,
        Long subjectId,
        List<Long> extraSubjectIds
) {
}
