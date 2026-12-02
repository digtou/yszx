package com.yunshu.zhixue.modules.subject.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 课程阶段（schema.sql 2.2）：挂载于学科下，是题目的挂载层级。
 * 唯一键 (subject_id, name) 不含 delete_flag，已删除同名亦占用（03 §6）。
 */
@Getter
@Setter
@TableName("stage")
public class Stage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属学科 → subject.id */
    private Long subjectId;

    /** 阶段名称（同学科内唯一） */
    private String name;

    /** 阶段图标（可空，留空由前端用默认图标） */
    private String icon;

    /** 排序号（越小越靠前） */
    private Integer sortOrder;

    /** 状态：1 启用 / 0 禁用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
