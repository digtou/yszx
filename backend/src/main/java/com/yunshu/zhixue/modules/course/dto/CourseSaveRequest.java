package com.yunshu.zhixue.modules.course.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 课程新增/编辑入参（04 A-C03/A-C04）。
 *
 * <p>`subjectIds` 为有序数组：第一个为主学科，其余为关联学科；
 * 新增时 `[]` = 「其他学科」兜底；编辑时缺省/null = 不修改，`[]` = 清空（置「其他学科」）。
 * `bvid` 可选，同库唯一（含逻辑删除行）。
 *
 * @param source 1 B站 / 2 其他
 */
public record CourseSaveRequest(

        @NotBlank(message = "课程名称不能为空")
        @Size(max = 100, message = "课程名称长度不能超过 100")
        String name,

        @Size(max = 20, message = "BV号长度不能超过 20")
        String bvid,

        @Size(max = 500, message = "封面 URL 长度不能超过 500")
        String coverUrl,

        @Min(value = 1, message = "时长须为正整数（分钟）")
        @Max(value = 100000, message = "时长超出合理范围")
        Integer durationMinutes,

        @Min(value = 1, message = "来源取值 1（B站）或 2（其他）")
        @Max(value = 2, message = "来源取值 1（B站）或 2（其他）")
        Integer source,

        @Size(max = 500, message = "课程链接长度不能超过 500")
        String link,

        List<Long> subjectIds
) {
}
