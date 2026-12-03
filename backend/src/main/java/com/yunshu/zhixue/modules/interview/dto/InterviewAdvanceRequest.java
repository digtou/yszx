package com.yunshu.zhixue.modules.interview.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * P-I03 面试推进请求（SSE POST body，04 §4.7 修订）：
 * 提交本轮作答，服务端结合上下文动态决策下一步（追问 / 抽取下一主问题 / 结束）。
 * 面试过程中不评分，评分统一在 finish 时进行（需求 3.8.2 修订）。
 */
@Data
public class InterviewAdvanceRequest {

    /** 环节：intro 开场白 / question 主问题 / followup 追问 */
    @NotBlank(message = "role 不能为空")
    private String role;

    /** 题号（role=intro 时不需要；question/followup 时 = 当前主问题 order） */
    private Integer order;

    /** 本轮作答 */
    @NotBlank(message = "studentAnswer 不能为空")
    @Size(max = 20000, message = "作答内容过长")
    private String studentAnswer;

    /** 本轮作答用时（秒，前端计时上报） */
    private Integer durationSeconds;
}
