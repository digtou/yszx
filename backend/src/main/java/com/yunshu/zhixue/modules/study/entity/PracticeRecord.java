package com.yunshu.zhixue.modules.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 刷题作答明细（schema.sql 3.1，学习统计事实来源）。
 *
 * <p>每次提交判分写一行（04 §4.4 P-P02 规则③）；DB 无作答快照列——
 * 作答内容不入库，仅错题经 wrong_question.last_answer 留痕（D4-8）。
 */
@Getter
@Setter
@TableName("practice_record")
public class PracticeRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 → student.id */
    private Long studentId;

    /** 题目 → question.id */
    private Long questionId;

    /** 练习模式：1 顺序 / 2 随机 */
    private Integer mode;

    /** 是否答对：1 对 / 0 错（简答 = 得分 ≥6） */
    private Integer isCorrect;

    /** 该题作答时长（秒），前端未上报为 null */
    private Integer durationSeconds;

    /** 作答时间（UTC） */
    private LocalDateTime practicedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
