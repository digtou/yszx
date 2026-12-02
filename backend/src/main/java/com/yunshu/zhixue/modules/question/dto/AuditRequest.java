package com.yunshu.zhixue.modules.question.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 题目审核入参（04 A-Q07）：pass=true → 已上架（清空驳回原因）；
 * pass=false → 已驳回（rejectReason 必填，写入 reject_reason，D4-9）。
 */
public record AuditRequest(

        @NotNull(message = "审核结果不能为空")
        Boolean pass,

        @Size(max = 255, message = "驳回原因长度不能超过 255")
        String rejectReason
) {
}
