package com.yunshu.zhixue.modules.interview.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * P-I02 发起面试请求（04 §4.7）。
 */
@Data
public class InterviewStartRequest {

    /** 技术方向 → subject.id */
    @NotNull(message = "subjectId 不能为空")
    private Long subjectId;

    /** 难度 1 简单 / 2 中等 / 3 困难 */
    @NotNull(message = "difficulty 不能为空")
    @Min(value = 1, message = "difficulty 取值 1~3")
    @Max(value = 3, message = "difficulty 取值 1~3")
    private Integer difficulty;

    /** 题量 3/5/8/10/15（服务端再按白名单校验） */
    @NotNull(message = "count 不能为空")
    @Min(value = 1, message = "count 至少 1 题")
    @Max(value = 15, message = "count 最多 15 题")
    private Integer count;
}
