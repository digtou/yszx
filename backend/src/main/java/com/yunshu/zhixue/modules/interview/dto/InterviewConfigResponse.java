package com.yunshu.zhixue.modules.interview.dto;

import java.util.List;

/**
 * P-I01 面试配置（04 §4.7）。
 *
 * @param subjects             技术方向（8 个 AI 学科，「其他学科」为课程兜底项不列入，需求 3.8.1）
 * @param difficulties         难度可选值 [1,2,3]
 * @param questionCountOptions 题量可选值 [3,5,8,10,15]
 * @param defaultCount         默认题量 10
 * @param remainingCount       今日剩余 AI 面试次数（Redis 当日配额）
 * @param timeoutMinutes       单问回答超时（固定 5 分钟）
 */
public record InterviewConfigResponse(
        List<SubjectOption> subjects,
        List<Integer> difficulties,
        int[] questionCountOptions,
        int defaultCount,
        long remainingCount,
        int timeoutMinutes
) {

    /** 技术方向项 */
    public record SubjectOption(long subjectId, String subjectName) {
    }
}
