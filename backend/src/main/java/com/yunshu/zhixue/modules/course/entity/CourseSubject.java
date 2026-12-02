package com.yunshu.zhixue.modules.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 课程-学科多学科关联表（schema.sql 2.4）：主学科在 course.subject_id，本表存额外学科。
 *
 * <p>唯一键 (course_id, subject_id) 不含 delete_flag，编辑时按 course_id
 * 差量对齐（更新命中行 / 插入新行 / 多余行置 delete_flag=1），不可先全删再全插（03 §4.4）。
 */
@Getter
@Setter
@TableName("course_subject")
public class CourseSubject {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程 → course.id */
    private Long courseId;

    /** 关联学科 → subject.id */
    private Long subjectId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
