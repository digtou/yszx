package com.yunshu.zhixue.modules.question.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 题目上架/下架入参（04 A-Q08/A-Q10）。
 * action=on = 上架/重新上架（仅「已下架 → 待审核」）；off = 下架（仅「已上架 → 已下架」）。
 */
public record StatusActionRequest(

        @NotBlank(message = "操作类型不能为空")
        @Pattern(regexp = "^(on|off)$", message = "action 取值 on/off")
        String action
) {
}
