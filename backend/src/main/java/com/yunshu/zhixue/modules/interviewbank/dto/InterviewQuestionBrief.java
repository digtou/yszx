package com.yunshu.zhixue.modules.interviewbank.dto;

/**
 * 面试题抽取结果（interview 模块 P-I02 出题取数用，经 Service+DTO 跨模块取数）。
 *
 * @param id              面试题 id（落 interview_question_score.question_id）
 * @param subjectId       学科
 * @param difficulty      难度 1/2/3
 * @param content         题干
 * @param referenceAnswer 参考答案（评分对照，不下发给前端）
 */
public record InterviewQuestionBrief(
        Long id,
        Long subjectId,
        Integer difficulty,
        String content,
        String referenceAnswer
) {
}
