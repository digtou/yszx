package com.yunshu.zhixue.modules.student.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 学员批量启用/禁用入参（04 A-U03）。
 *
 * @param ids    学员 id 列表（非空、去重、每项 >0、最多 100 个，服务端去重校验）
 * @param status 1 已启用 / 0 已禁用
 */
public record BatchStatusRequest(

        @NotEmpty(message = "学员 id 不能为空")
        @Size(max = 100, message = "单次最多 100 个学员")
        List<Long> ids,

        @NotNull(message = "状态不能为空")
        @Min(value = 0, message = "状态取值 0 或 1")
        @Max(value = 1, message = "状态取值 0 或 1")
        Integer status
) {
}
