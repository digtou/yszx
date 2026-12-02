package com.yunshu.zhixue.modules.question.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 题目新增/编辑入参（04 A-Q04/A-Q05）：编辑为全量覆盖（含 options 差量对齐与 answer 覆盖）。
 *
 * <p>`options` 仅单选/多选必填（有序数组 2~6 项，按顺序落 A~F）；单选恰 1 个正确、多选 ≥1 个。
 * `answer` 仅判断/简答有意义（判断取「正确/错误」，简答为参考答案原文可留空）；
 * 单选/多选传入时忽略并按 null 落库。编辑保持原状态（Q2）。
 *
 * @param type   1 单选 / 2 多选 / 3 判断 / 4 简答
 */
public record QuestionSaveRequest(

        @NotNull(message = "所属阶段不能为空")
        Long stageId,

        @NotNull(message = "题型不能为空")
        @Min(value = 1, message = "题型取值 1~4")
        @Max(value = 4, message = "题型取值 1~4")
        Integer type,

        @NotNull(message = "难度不能为空")
        @Min(value = 1, message = "难度取值 1~3")
        @Max(value = 3, message = "难度取值 1~3")
        Integer difficulty,

        @NotBlank(message = "题干不能为空")
        String content,

        List<OptionInput> options,

        String answer,

        String analysis,

        String tags
) {

    /** 选项入参（有序；服务端按顺序落 A~F） */
    public record OptionInput(

            @NotBlank(message = "选项内容不能为空")
            @Size(max = 500, message = "选项内容长度不能超过 500")
            String text,

            @NotNull(message = "选项正确标记不能为空")
            Boolean correct
    ) {
    }
}
