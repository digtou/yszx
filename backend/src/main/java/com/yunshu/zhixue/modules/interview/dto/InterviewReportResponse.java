package com.yunshu.zhixue.modules.interview.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * P-I05 面试报告详情（04 §4.7 + 需求 3.8.3 报告头元信息）。
 *
 * @param overallScore   综合评分 0.0~10.0
 * @param trendDelta     相比上一条面试的分差（无上一条为 null，前端不展示趋势）
 * @param dimensions     6 维能力分
 * @param strengths      优点
 * @param weaknesses     待提升项（问题 + 指导性建议）
 * @param suggestions    改进建议
 * @param improveCards   3 张能力提升卡
 * @param questionReviews 逐题回放（题干/作答/得分/评语）
 * @param aiCoverage     快照题占比（0.0~1.0，报告「AI 智能出题」覆盖率）
 * @param recordId       面试记录 id
 * @param subjectId      技术方向
 * @param subjectName    技术方向名
 * @param difficulty     难度 1/2/3
 * @param questionCount  题数
 * @param answeredCount  已作答题数
 * @param totalDuration  累计时长（秒）
 * @param completedAt    完成时间（上海展示时区）
 */
public record InterviewReportResponse(
        BigDecimal overallScore,
        BigDecimal trendDelta,
        List<Dimension> dimensions,
        List<String> strengths,
        List<Weakness> weaknesses,
        List<String> suggestions,
        List<Card> improveCards,
        List<QuestionReview> questionReviews,
        double aiCoverage,
        Long recordId,
        Long subjectId,
        String subjectName,
        Integer difficulty,
        Integer questionCount,
        int answeredCount,
        Integer totalDuration,
        String completedAt
) {

    /** 能力维度分 */
    public record Dimension(String name, int score) {
    }

    /** 待提升项 */
    public record Weakness(String issue, String advice) {
    }

    /** 能力提升卡 */
    public record Card(String title, String content) {
    }

    /** 逐题回放 */
    public record QuestionReview(int order, String questionText, String studentAnswer,
                                 BigDecimal score, String feedback) {
    }
}
