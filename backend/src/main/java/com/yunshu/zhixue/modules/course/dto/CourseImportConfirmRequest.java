package com.yunshu.zhixue.modules.course.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 课程导入确认入参（04 A-C07，两段式②）：仅携带预览 token。
 */
public record CourseImportConfirmRequest(

        @NotBlank(message = "预览 token 不能为空")
        String previewToken
) {
}
