package com.yunshu.zhixue.modules.question.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 题库题目（schema.sql 2.5）：挂载于阶段下。
 *
 * <p>状态机（附录 D）：新增/导入 → 待审核(3)；审核通过 → 已上架(1)；审核不通过 → 已驳回(5)；
 * 下架：已上架 → 已下架(2)；重新上架：已下架 → 待审核(3)（重新进审核队列）；
 * 重新提交：已驳回 → 待审核(3)。编辑保持原状态。status=4 草稿为预留值不启用。
 */
@Getter
@Setter
@TableName("question")
public class Question {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属阶段 → stage.id */
    private Long stageId;

    /** 题型：1 单选 / 2 多选 / 3 判断 / 4 简答 */
    private Integer type;

    /** 难度：1 简单 / 2 中等 / 3 困难 */
    private Integer difficulty;

    /** 题干 */
    private String content;

    /** 判断/简答答案通道（判断存「正确/错误」，简答存参考答案原文；单选/多选为 NULL） */
    private String answer;

    /** 答案解析（可空） */
    private String analysis;

    /** 标签（半角逗号分隔多值，可空） */
    private String tags;

    /** 状态：1 已上架 / 2 已下架 / 3 待审核 / 4 草稿（预留） / 5 已驳回 */
    private Integer status;

    /** 驳回原因（审核不通过写入，通过/重新提交清空，D4-9） */
    private String rejectReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
