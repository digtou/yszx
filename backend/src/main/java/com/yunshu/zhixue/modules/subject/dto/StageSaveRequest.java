package com.yunshu.zhixue.modules.subject.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 阶段新增/编辑入参（04 A-S07/A-S08）：同学科内阶段名唯一。
 * 图标选填（留空由前端用默认图标，03 stage.icon 可空）。
 */
public record StageSaveRequest(

        @NotBlank(message = "阶段名称不能为空")
        @Size(max = 50, message = "阶段名称长度不能超过 50")
        String name,

        @Size(max = 50, message = "阶段图标长度不能超过 50")
        String icon,

        @Min(value = 0, message = "排序号不能小于 0")
        @Max(value = 9999, message = "排序号不能大于 9999")
        Integer sortOrder
) {
}
