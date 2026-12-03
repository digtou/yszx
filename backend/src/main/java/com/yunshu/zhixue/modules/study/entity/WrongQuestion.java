package com.yunshu.zhixue.modules.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 错题本（schema.sql 3.2，每人每题一行，唯一键 uk_wrong_question）。
 *
 * <p>状态机（04 §4.4 P-P02 规则④⑤ / Q1）：答错新增或累加 error_count 并回写
 * last_answer 快照；答对累加 corrected_count，连续 3 次置 status=2 已掌握；
 * 已掌握再答错回退 status=1 且 corrected_count 归零。
 */
@Getter
@Setter
@TableName("wrong_question")
public class WrongQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 → student.id */
    private Long studentId;

    /** 题目 → question.id */
    private Long questionId;

    /** 错误次数（≥3 高频易错 / =2 多次错误 / <2 偶尔错误） */
    private Integer errorCount;

    /** 已纠正次数（答对 +1，达 3 自动置已掌握） */
    private Integer correctedCount;

    /** 状态：1 待复习 / 2 已掌握 */
    private Integer status;

    /** 最近答错时间（UTC） */
    private LocalDateTime lastWrongAt;

    /** 最近一次错误作答快照（D4-8，支撑「你的答案」） */
    private String lastAnswer;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
