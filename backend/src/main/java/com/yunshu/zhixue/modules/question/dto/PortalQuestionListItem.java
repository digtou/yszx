package com.yunshu.zhixue.modules.question.dto;

import java.util.List;

/**
 * P-B03 题目列表项（04 §4.3，公开浏览）：不含选项/解析/答案（D4-2）。
 *
 * @param doneCount     该题作答人次（practice_record 聚合）
 * @param accuracyRate  正确率整数百分比（无作答记 0，前端按 doneCount=0 隐藏）
 */
public record PortalQuestionListItem(
        Long id,
        Integer type,
        Integer difficulty,
        String content,
        String subjectName,
        String stageName,
        List<String> tags,
        long doneCount,
        int accuracyRate
) {
}
