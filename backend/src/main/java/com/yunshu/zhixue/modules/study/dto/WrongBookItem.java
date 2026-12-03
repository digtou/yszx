package com.yunshu.zhixue.modules.study.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * P-W02 错题列表项（04 §4.5，D4-8）。
 *
 * @param userAnswer     `wrong_question.last_answer` 快照原样（客观题=选项标识、简答=作答文本）
 * @param correctAnswer  组装字段（单选=正确项标识 / 多选=标识集合 / 判断=正确/错误 / 简答=参考答案）
 * @param lastWrongAt    最近答错时间（上海展示时区）
 */
public record WrongBookItem(
        Long id,
        Long questionId,
        Integer type,
        String content,
        List<OptionItem> options,
        String correctAnswer,
        String userAnswer,
        String analysis,
        Integer errorCount,
        Integer correctedCount,
        Integer status,
        LocalDateTime lastWrongAt
) {

    /** 选项（仅 key + text；判断/简答为空数组） */
    public record OptionItem(String key, String text) {
    }
}
