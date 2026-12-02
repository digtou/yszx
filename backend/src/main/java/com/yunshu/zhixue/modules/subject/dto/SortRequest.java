package com.yunshu.zhixue.modules.subject.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 上移/下移入参（04 A-S05/A-S09）：逐次移动一格，首/末位再移动为空操作。
 */
public record SortRequest(

        @NotNull(message = "目标 id 不能为空")
        Long id,

        @NotBlank(message = "移动方向不能为空")
        @Pattern(regexp = "^(up|down)$", message = "move 取值 up/down")
        String move
) {
}
