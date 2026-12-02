package com.yunshu.zhixue.modules.question.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 题目选项（schema.sql 2.6）：判断/简答无选项行。
 *
 * <p>option_key 从 A 起连续无空洞（最多 F）；唯一键 (question_id, option_key) 不含 delete_flag，
 * 编辑按 key 差量对齐（命中复活/多余逻辑删除/缺的插入），不可先全删再全插（03 §4.4）。
 */
@Getter
@Setter
@TableName("question_option")
public class QuestionOption {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属题目 → question.id */
    private Long questionId;

    /** 选项标识：A~F */
    private String optionKey;

    /** 选项内容 */
    private String optionText;

    /** 是否正确项：1 是 / 0 否 */
    private Integer isCorrect;

    /** 选项排序 */
    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
