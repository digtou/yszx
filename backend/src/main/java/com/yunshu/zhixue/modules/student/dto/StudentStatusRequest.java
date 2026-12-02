package com.yunshu.zhixue.modules.student.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 学员启用/禁用入参（04 A-U02）。
 *
 * @param status 1 已启用 / 0 已禁用
 */
public record StudentStatusRequest(

        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态取值 0 或 1")
        @Max(value = 1, message = "状态取值 0 或 1")
        Integer status
) {
}
