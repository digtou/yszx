package com.yunshu.zhixue.modules.subject.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 学科新增/编辑入参（04 A-S03/A-S04）：名称唯一（含逻辑删除行）。
 */
public record SubjectSaveRequest(

        @NotBlank(message = "学科名称不能为空")
        @Size(max = 50, message = "学科名称长度不能超过 50")
        String name,

        @NotBlank(message = "学科图标不能为空")
        @Size(max = 50, message = "学科图标长度不能超过 50")
        String icon,

        @NotBlank(message = "学科描述不能为空")
        @Size(max = 255, message = "学科描述长度不能超过 255")
        String description,

        @Min(value = 0, message = "排序号不能小于 0")
        @Max(value = 9999, message = "排序号不能大于 9999")
        Integer sortOrder,

        @NotBlank(message = "主题颜色不能为空")
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "主题颜色须为 #RRGGBB 格式")
        String themeColor
) {
}
