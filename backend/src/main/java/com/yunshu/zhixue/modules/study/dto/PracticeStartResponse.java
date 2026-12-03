package com.yunshu.zhixue.modules.study.dto;

import java.util.List;

/**
 * P-P01 开始练习响应（04 §4.4）：题目卡**不含答案与解析**（判分后经 P-P02 返回）。
 * 判断题 options 为空数组，由前端按「正确 / 错误」渲染。
 */
public record PracticeStartResponse(
        String practiceId,
        String title,
        List<QuestionCard> questions
) {

    /** 题目卡 */
    public record QuestionCard(Long id, Integer type, Integer difficulty, String content,
                               List<OptionItem> options) {
    }

    /** 选项（仅 key + text，不含正误） */
    public record OptionItem(String key, String text) {
    }
}
