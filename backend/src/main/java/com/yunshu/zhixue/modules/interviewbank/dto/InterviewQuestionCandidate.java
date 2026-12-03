package com.yunshu.zhixue.modules.interviewbank.dto;

/**
 * 面试题候选项（动态抽题候选清单：仅 id + 题干，供 AI 决策时选题，不带参考答案省 token）。
 *
 * @param id      面试题 id
 * @param content 题干
 */
public record InterviewQuestionCandidate(Long id, String content) {
}
