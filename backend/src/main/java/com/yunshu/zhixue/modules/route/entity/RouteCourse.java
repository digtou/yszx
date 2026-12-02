package com.yunshu.zhixue.modules.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 路线-课程关联（schema.sql 2.10）：sort_order 即学习顺序，允许空洞（移除不重排）。
 *
 * <p>唯一键 (route_id, course_id) 不含 delete_flag：移除为逻辑删除、重新添加需复活旧行，
 * 差量口径同 course_subject（03 §4.4）。
 */
@Getter
@Setter
@TableName("route_course")
public class RouteCourse {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学习路线 → learning_route.id */
    private Long routeId;

    /** 课程 → course.id（可含跨学科补充课程） */
    private Long courseId;

    /** 课程顺序（顺序即学习顺序） */
    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
