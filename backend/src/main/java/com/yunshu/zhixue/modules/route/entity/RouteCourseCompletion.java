package com.yunshu.zhixue.modules.route.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 学员课程完成记录（schema.sql 2.11，「标记已学完」）。
 *
 * <p>唯一键 (student_id, route_course_id) 保证重复标记幂等；
 * 只能标记、不可取消（04 §4.6 P-R03，不提供取消接口）。
 */
@Getter
@Setter
@TableName("route_course_completion")
public class RouteCourseCompletion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 学员 → student.id */
    private Long studentId;

    /** 路线课程 → route_course.id */
    private Long routeCourseId;

    /** 完成时间（UTC，首次标记时写入且不再变更） */
    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
