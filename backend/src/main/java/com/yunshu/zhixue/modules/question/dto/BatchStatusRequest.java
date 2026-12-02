package com.yunshu.zhixue.modules.question.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 批量上架/下架入参（04 A-Q10）：仅对可流转行执行，跳过不报错。
 */
public record BatchStatusRequest(

        @NotEmpty(message = "请选择目标题目")
        List<@NotNull @Positive Long> ids,

        @NotBlank(message = "操作类型不能为空")
        @Pattern(regexp = "^(on|off)$", message = "action 取值 on/off")
        String action
) {
}
