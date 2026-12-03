package com.yunshu.zhixue.modules.interview.dto;

import java.math.BigDecimal;

/**
 * P-I04 结束面试响应。
 *
 * @param reportId     生成的报告 id（interview_report.id）
 * @param overallScore 综合评分（0.0~10.0，已抽主问题平均分）
 */
public record InterviewFinishResponse(Long reportId, BigDecimal overallScore) {
}
