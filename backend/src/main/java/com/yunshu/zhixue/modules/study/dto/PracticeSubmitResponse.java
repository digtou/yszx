package com.yunshu.zhixue.modules.study.dto;

import java.util.List;

/**
 * P-P02 提交作答响应（04 §4.4）：判分结果 + 正确答案展示值 + 解析；
 * 简答附 aiFeedback（AI 评分卡数据），降级时 degraded=true。
 */
public record PracticeSubmitResponse(
        List<ResultItem> results
) {

    public record ResultItem(
            Long questionId,
            Integer type,
            Boolean isCorrect,
            Integer score,
            String answer,
            String analysis,
            AiFeedback aiFeedback,
            Boolean degraded
    ) {
    }

    /** 简答 AI 评分卡（reference = 参考答案原文） */
    public record AiFeedback(
            Integer score,
            String feedback,
            List<String> keyPoints,
            String reference
    ) {
    }
}
