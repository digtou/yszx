package com.yunshu.zhixue.modules.question.dto;

import java.time.LocalDateTime;

/**
 * 题目列表行（04 A-Q02）：ID/题干/阶段（含所属学科）/类型/难度/状态/创建时间。
 *
 * @param type   1 单选 / 2 多选 / 3 判断 / 4 简答
 * @param status 1 已上架 / 2 已下架 / 3 待审核 / 5 已驳回
 */
public record QuestionRow(
        Long id,
        String content,
        Long stageId,
        String stageName,
        Long subjectId,
        String subjectName,
        Integer type,
        Integer difficulty,
        Integer status,
        String rejectReason,
        String tags,
        LocalDateTime createdAt
) {
}
