package com.yunshu.zhixue.modules.question.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 题目批量入参（04 A-Q10 批量上下架 / A-Q11 批量删除）。
 * A-Q10 仅对可流转行执行、跳过不可流转行（返回 updatedCount/skippedCount，不因跳过报错）。
 */
public record BatchIdsRequest(

        @NotEmpty(message = "请选择目标题目")
        List<@NotNull @Positive Long> ids
) {
}
