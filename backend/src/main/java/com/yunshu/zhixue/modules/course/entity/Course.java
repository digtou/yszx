package com.yunshu.zhixue.modules.course.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * B 站课程库（schema.sql 2.3）。
 *
 * <p>`bvid` 全库唯一（唯一键不含 delete_flag，已删除同名亦占用）；
 * `subject_id` 为主学科，NULL=「其他学科」兜底（D3-1），额外学科在 course_subject；
 * `sort_order` 为导入批次展示排序号，NULL=非导入批次（手动新增），排在导入批次之后。
 */
@Getter
@Setter
@TableName("course")
public class Course {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 课程名称 */
    private String name;

    /** 封面 URL（外链，可空） */
    private String coverUrl;

    /** 时长（分钟），展示转 小时:分钟 */
    private Integer durationMinutes;

    /** 课程来源：1 B站 / 2 其他 */
    private Integer source;

    /** 课程播放链接（可空） */
    private String link;

    /** B 站 BV 号（全库唯一，可空） */
    private String bvid;

    /** 主学科 → subject.id；NULL=「其他学科」 */
    private Long subjectId;

    /** 导入批次展示排序号；NULL=非导入批次课程 */
    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleteFlag;
}
