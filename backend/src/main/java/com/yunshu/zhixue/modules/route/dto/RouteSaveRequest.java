package com.yunshu.zhixue.modules.route.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 学习路线新建/编辑入参（04 A-R02/A-R03）。
 *
 * <p>不含课程字段——课程经 A-R07 单独追加（D4-12②）；路线允许重名。
 * `status` 取 1 启用 / 0 禁用：新建缺省 1，编辑缺省保持原值。
 */
public record RouteSaveRequest(

        @NotBlank(message = "路线名称不能为空")
        @Size(max = 100, message = "路线名称长度不能超过 100")
        String name,

        @NotNull(message = "关联学科不能为空")
        Long subjectId,

        @Size(max = 100, message = "适合学历长度不能超过 100")
        String targetEducation,

        @Size(max = 50, message = "路线图标长度不能超过 50")
        String icon,

        @Size(max = 1000, message = "路线描述长度不能超过 1000")
        String description,

        @Min(value = 0, message = "状态取值 0 或 1")
        @Max(value = 1, message = "状态取值 0 或 1")
        Integer status
) {
}
