package com.yunshu.zhixue.modules.ai.dto;

import java.util.List;

/**
 * AI 面试报告草稿（04 §4.7 P-I04：finish 时 AI 生成 6 维评估，落库由调用方负责）。
 *
 * <p>本 DTO 由 ai 层产出、interview 模块序列化写入 interview_report 各 JSON 列，
 * ai 模块不感知业务表结构（02 §4.4）。
 *
 * @param dimensions   6 维能力分（name 维度名、score 0~10）
 * @param strengths    优点列表
 * @param weaknesses   待提升项（issue 问题描述 + advice 一句指导性建议，需求 3.8.3）
 * @param suggestions  改进建议列表
 * @param improveCards 3 张能力提升卡（推荐题目/推荐课程/推荐再次面试，仅指导性文案）
 */
public record InterviewReportDraft(
        List<Dimension> dimensions,
        List<String> strengths,
        List<Weakness> weaknesses,
        List<String> suggestions,
        List<Card> improveCards
) {

    /** 能力维度分 */
    public record Dimension(String name, int score) {
    }

    /** 待提升项：问题描述 + 一句指导性建议 */
    public record Weakness(String issue, String advice) {
    }

    /** 能力提升卡（title 固定三类，content 为指导性文案） */
    public record Card(String title, String content) {
    }
}
