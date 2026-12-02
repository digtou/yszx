package com.yunshu.zhixue.modules.question.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 题目详情（04 A-Q03）：题干/选项/答案/解析/阶段/标签/答题统计。
 *
 * <p>`answer` 取值随题型：判断 =「正确/错误」文本、简答 = 参考答案原文（保留换行、可空）、
 * 单选/多选 = null（正确项只在选项行）。`accuracyRate` 为整数百分比（无作答记 0）。
 */
public record QuestionDetailResponse(
        Long id,
        Long stageId,
        String stageName,
        Long subjectId,
        String subjectName,
        Integer type,
        Integer difficulty,
        String content,
        List<OptionItem> options,
        String answer,
        String analysis,
        String tags,
        Integer status,
        String rejectReason,
        LocalDateTime createdAt,
        long doneCount,
        long correctCount,
        int accuracyRate
) {

    /** 选项项（按 sort_order） */
    public record OptionItem(String optionKey, String optionText, Boolean isCorrect) {
    }
}
