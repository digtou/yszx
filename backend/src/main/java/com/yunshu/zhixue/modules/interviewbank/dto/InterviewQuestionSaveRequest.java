package com.yunshu.zhixue.modules.interviewbank.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 面试题录入/编辑入参（04 A-I03/A-I04）：编辑为全量覆盖（未填即清空，同 A-Q05）。
 *
 * <p>`topic` 自由输入、不比对词表（D4-20），留空即未分类（落库 NULL）；
 * `tags` 逗号分隔字符串入参（04 §2 多值字段口径），服务端归一为半角逗号存储。
 * 编辑不改变来源三字段（D4-19）。
 *
 * @param difficulty 1 简单 / 2 中等 / 3 困难，缺省 2（中等）
 */
public record InterviewQuestionSaveRequest(

        @NotNull(message = "所属学科不能为空")
        Long subjectId,

        @NotBlank(message = "题干不能为空")
        String content,

        String referenceAnswer,

        String topic,

        @Min(value = 1, message = "难度取值 1~3")
        @Max(value = 3, message = "难度取值 1~3")
        Integer difficulty,

        String tags
) {
}
