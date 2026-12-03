package com.yunshu.zhixue.modules.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 面试逐题评分（schema.sql 4.4；题干快照支撑回放，D4-6）。
 *
 * <p>{@code questionId} 可空 = AI 快照题；{@code questionText} 恒为题干快照，
 * 不受原题修改影响。
 */
@Getter
@Setter
@TableName("interview_question_score")
public class InterviewQuestionScore {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 面试记录 → interview_record.id */
    private Long interviewRecordId;

    /** 第 N 题（1 起） */
    private Integer questionOrder;

    /** 面试题 → interview_question.id（null = AI 快照题） */
    private Long questionId;

    /** 题干快照 */
    private String questionText;

    /** 学员作答（未作答为 null） */
    private String studentAnswer;

    /** 本题得分 0.0~10.0 */
    private BigDecimal score;

    /** AI 评分理由/反馈 */
    private String aiFeedback;

    private java.time.LocalDateTime createdAt;

    private java.time.LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
