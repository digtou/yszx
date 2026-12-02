package com.yunshu.zhixue.modules.subject.dto;

/**
 * 学科统计卡（04 A-S01）：宽口径，只排除逻辑删除，不按 status 过滤（阶段 7 确认）。
 */
public record SubjectStatsResponse(
        long subjectCount,
        long subjectWithStageCount,
        long stageCount,
        long questionCount
) {
}
