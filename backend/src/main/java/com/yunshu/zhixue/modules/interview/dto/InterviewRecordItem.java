package com.yunshu.zhixue.modules.interview.dto;

import java.math.BigDecimal;

/**
 * P-I07 面试记录列表项（04 §4.7）。
 *
 * @param recordId     记录 id
 * @param subjectId    技术方向
 * @param subjectName  技术方向名
 * @param difficulty   难度 1/2/3
 * @param questionCount 题数
 * @param overallScore 综合评分 0.0~10.0（可空显示「-」）
 * @param totalDuration 累计时长（秒）
 * @param completedAt  完成时间（上海展示时区）
 * @param reportId     报告 id（interview_report.id；跳转报告页用此 id，null = 无报告）
 * @param hasReport    是否已生成报告（无报告时前端隐藏「查看报告」）
 */
public record InterviewRecordItem(
        Long recordId,
        Long subjectId,
        String subjectName,
        Integer difficulty,
        Integer questionCount,
        BigDecimal overallScore,
        Integer totalDuration,
        String completedAt,
        Long reportId,
        Boolean hasReport
) {
}
