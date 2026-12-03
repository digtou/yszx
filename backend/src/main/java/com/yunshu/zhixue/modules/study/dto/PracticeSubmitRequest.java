package com.yunshu.zhixue.modules.study.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * P-P02 提交作答入参（04 §4.4）。
 *
 * <p>只提交本次已作答的题目（可逐题或批量）；未作答/空作答由服务端以 10000 拒绝。
 * 路径参数 practiceId 为前端会话标识，本请求体不携带。
 *
 * @param answers 已作答明细
 * @param mode    练习模式（缺省 1），落 practice_record.mode
 */
public record PracticeSubmitRequest(
        @NotEmpty(message = "作答不能为空")
        List<AnswerItem> answers,
        Integer mode
) {

    /**
     * 单题作答：answer 表示——单选 = 选项标识（如 "A"）；多选 = 标识集合（"A,C"）；
     * 判断 = "正确"/"错误"；简答 = 作答原文。
     */
    public record AnswerItem(
            @NotNull(message = "questionId 不能为空")
            Long questionId,
            String answer,
            Integer durationSeconds
    ) {
    }
}
