package com.yunshu.zhixue.modules.system.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 批量启用/禁用入参（04 A-M04）：目标含当前登录账号直接拒绝（X6）。
 */
public record UserBatchStatusRequest(

        @NotEmpty(message = "请选择目标用户")
        List<@NotNull Long> ids,

        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态取值 0 或 1")
        @Max(value = 1, message = "状态取值 0 或 1")
        Integer status
) {
}
