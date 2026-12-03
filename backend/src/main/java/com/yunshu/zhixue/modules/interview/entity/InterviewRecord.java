package com.yunshu.zhixue.modules.interview.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 面试记录（schema.sql 4.4，仅已完成会话落库，D4-4/D16）。
 */
@Getter
@Setter
@TableName("interview_record")
public class InterviewRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 → student.id */
    private Long studentId;

    /** 学科 → subject.id */
    private Long subjectId;

    /** 难度：1 简单 / 2 中等 / 3 困难 */
    private Integer difficulty;

    /** 题数（3/5/8/10/15） */
    private Integer questionCount;

    /** 综合评分（各题平均，0.0~10.0） */
    private BigDecimal overallScore;

    /** 累计时长（秒） */
    private Integer totalDuration;

    /** 开始时间（UTC） */
    private LocalDateTime startedAt;

    /** 完成时间（UTC） */
    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
