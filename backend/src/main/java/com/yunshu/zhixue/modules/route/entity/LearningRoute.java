package com.yunshu.zhixue.modules.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 学习路线（schema.sql 2.9）：单学科归属，引用课程库课程，顺序即学习顺序。
 * 无唯一约束——路线允许重名（04 §5.7，不返回 30001）。
 */
@Getter
@Setter
@TableName("learning_route")
public class LearningRoute {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 路线名称（允许重名） */
    private String name;

    /** 关联学科 → subject.id（单学科） */
    private Long subjectId;

    /** 状态：1 启用 / 0 禁用（仅影响学员端可见性） */
    private Integer status;

    /** 路线图标（可空，空值前端用学科图标兜底） */
    private String icon;

    /** 适合学历（可空） */
    private String targetEducation;

    /** 路线描述（可空） */
    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
