package com.yunshu.zhixue.modules.stats.dto;

/**
 * 首页热门阶段（04 P-H02，公开）：未删除学科 + 启用阶段，
 * 按该阶段已上架题目数倒序，全部返回不设上限。
 */
public record HotStageItem(
        Long stageId,
        Long subjectId,
        String subjectName,
        String stageName,
        long questionCount
) {
}
