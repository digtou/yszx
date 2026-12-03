package com.yunshu.zhixue.modules.study.dto;

/**
 * P-P01 开始练习入参（04 §4.4）。
 *
 * @param source     练习来源：question 题目卡直接练 / subject 按学科阶段组卷 / wrong_redo 错题重做
 * @param questionId source=question 时必填（服务端校验，缺失 → 10000）
 * @param subjectId  source=subject 可选学科限定（与 stageId 可同时传，按 AND 过滤）
 * @param stageId    source=subject 可选阶段限定
 * @param type       题型过滤：1 单选 / 2 多选 / 3 判断 / 4 简答
 * @param difficulty 难度过滤：1 简单 / 2 中等 / 3 困难
 * @param count      题量（1~50，缺省 50；候选不足按实际数量出卷）
 * @param mode       练习模式：1 顺序 / 2 随机（缺省 1）
 * @param practiceId 前端生成的会话标识，服务端原样回传不校验（A6）
 */
public record PracticeStartRequest(
        String source,
        Long questionId,
        Long subjectId,
        Long stageId,
        Integer type,
        Integer difficulty,
        Integer count,
        Integer mode,
        String practiceId
) {
}
